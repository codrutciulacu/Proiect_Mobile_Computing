package com.university.proiect.mobile.computing

import android.app.Application
import android.util.Log
import com.university.proiect.mobile.computing.data.auth.AccountDataSetup
import com.university.proiect.mobile.computing.data.auth.AuthRepository
import com.university.proiect.mobile.computing.data.auth.AuthState
import com.university.proiect.mobile.computing.data.auth.LocalUserData
import com.university.proiect.mobile.computing.data.auth.RoomLocalUserData
import com.university.proiect.mobile.computing.data.auth.SharedPrefsLastUserStore
import com.university.proiect.mobile.computing.data.auth.SupabaseAuthRepository
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.remote.SupabaseProvider
import com.university.proiect.mobile.computing.data.remote.SupabaseRecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.SupabaseReviewRemoteDataSource
import com.university.proiect.mobile.computing.data.repository.OfflineFirstReviewRepository
import com.university.proiect.mobile.computing.data.repository.ReviewRepository
import com.university.proiect.mobile.computing.data.repository.localEpochDay
import com.university.proiect.mobile.computing.data.seed.StarterRecipeSeeder
import dagger.hilt.android.HiltAndroidApp
import com.university.proiect.mobile.computing.data.auth.RemoteRefresh
import com.university.proiect.mobile.computing.data.remote.SupabaseFavoriteRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.SupabaseMealPlanRemoteDataSource
import com.university.proiect.mobile.computing.data.sync.FavoritesRefresh
import com.university.proiect.mobile.computing.data.sync.PendingChangeUploader
import com.university.proiect.mobile.computing.data.sync.RemoteDataRefresh
import com.university.proiect.mobile.computing.data.sync.RoomDownloadedDataWriter
import com.university.proiect.mobile.computing.data.sync.RoomPendingChangeStore
import com.university.proiect.mobile.computing.data.sync.RoomServerCopyWriter
import com.university.proiect.mobile.computing.data.sync.SyncRunner
import com.university.proiect.mobile.computing.data.sync.SyncWorker
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/**
 * App-wide setup that must run once per process, before any screen needs data.
 */
@HiltAndroidApp
class SpoonfulApplication : Application() {

    /** Lives as long as the process; for work that must not be cancelled with a screen. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    /**
     * Objects are built here by hand until Hilt is added (#67); each class gets what it needs
     * through its constructor, so Hilt only has to take over this list.
     * Needs Supabase settings in local.properties (see SupabaseProvider.isConfigured).
     */
    val authRepository: AuthRepository by lazy { SupabaseAuthRepository(SupabaseProvider.client.auth) }

    val localUserData: LocalUserData by lazy {
        RoomLocalUserData(
            database = database,
            pendingChangeStore = RoomPendingChangeStore(database.recipeDao(), database.mealPlanDao())
        )
    }

    /** Reviews (#62): cached in Room, refreshed from Supabase. For the recipe screen (#64). */
    val reviewRepository: ReviewRepository by lazy {
        OfflineFirstReviewRepository(
            reviewDao = database.reviewDao(),
            remote = SupabaseReviewRemoteDataSource(SupabaseProvider.client)
        )
    }

    /**
     * Download of the user's recipes and meal plan into Room (#25). Throws if a download fails,
     * so the sync run asks for a retry. Built only when it runs, like the upload, so a missing
     * Supabase config cannot crash the app.
     */
    private val recipesRefresh = RemoteRefresh {
        val summary = RemoteDataRefresh(
            recipes = SupabaseRecipeRemoteDataSource(SupabaseProvider.client),
            meals = SupabaseMealPlanRemoteDataSource(SupabaseProvider.client),
            writer = RoomDownloadedDataWriter(database)
        ).refresh()
        Log.i(TAG, "Refresh from Supabase: $summary")
    }

    /**
     * Download from the server into Room. Used after sign-in (AccountDataSetup) and after every
     * upload (SyncRunner, #27). Favorites (#59) come after the recipes, because a favorite is
     * stored on its recipe row.
     */
    private val remoteRefresh = RemoteRefresh {
        recipesRefresh.refreshFromRemote()
        FavoritesRefresh.forRoom(
            remote = SupabaseFavoriteRemoteDataSource(SupabaseProvider.client),
            recipeDao = database.recipeDao()
        ).refresh()
    }

    /** One sync run (#27): upload the pending changes (#26), then [remoteRefresh]. Used by SyncWorker. */
    val syncRunner: SyncRunner by lazy {
        SyncRunner(
            isSignedIn = {
                SupabaseProvider.isConfigured &&
                    authRepository.authState.first { it !is AuthState.Loading } is AuthState.SignedIn
            },
            // Built only when a run needs it, so a missing Supabase config cannot crash the app.
            upload = {
                PendingChangeUploader(
                    store = RoomPendingChangeStore(database.recipeDao(), database.mealPlanDao()),
                    recipes = SupabaseRecipeRemoteDataSource(SupabaseProvider.client),
                    meals = SupabaseMealPlanRemoteDataSource(SupabaseProvider.client),
                    favorites = SupabaseFavoriteRemoteDataSource(SupabaseProvider.client),
                    serverCopies = RoomServerCopyWriter(database.recipeDao(), database.mealPlanDao())
                ).uploadAll()
            },
            refresh = remoteRefresh
        )
    }

    val accountDataSetup: AccountDataSetup by lazy {
        AccountDataSetup(
            lastUser = SharedPrefsLastUserStore(this),
            clearLocalData = { localUserData.clear() },
            hasLocalRecipes = { database.recipeDao().count() > 0 },
            recipeRemote = SupabaseRecipeRemoteDataSource(SupabaseProvider.client),
            seedStarterRecipes = { StarterRecipeSeeder(database.recipeDao()).seedIfEmpty() },
            remoteRefresh = remoteRefresh
        )
    }

    override fun onCreate() {
        super.onCreate()
        // At app start (#28): uploads edits left from the last session. SyncRunner does
        // nothing when no one is signed in, so this is safe before the sign-in check.
        SyncWorker.enqueue(this)
        if (SupabaseProvider.isConfigured) {
            // After each sign-in (and at every start of a signed-in app): starter recipes for a
            // new account, or the user's data on a new phone (#78). Was a plain seed before.
            applicationScope.launch {
                authRepository.authState
                    .distinctUntilChanged()
                    .filterIsInstance<AuthState.SignedIn>()
                    .collect { signedIn ->
                        try {
                            Log.i(TAG, "Account data setup: ${accountDataSetup.run(signedIn.userId)}")
                        } catch (e: Exception) {
                            // A convenience; the app still works with an empty database.
                            Log.e(TAG, "Account data setup failed", e)
                        }
                        // After sign-in (#28): upload what was edited or seeded (the starter
                        // recipes of a new account) and download the server data.
                        SyncWorker.enqueue(this@SpoonfulApplication)
                    }
            }
        }
        applicationScope.launch {
            try {
                // Shopping-list checks of periods that ended more than a month ago are not
                // needed any more; drop them so the table does not grow forever.
                val today = localEpochDay(System.currentTimeMillis())
                database.shoppingListDao().deleteChecksEndingBefore(today - OLD_CHECKS_DAYS)
            } catch (e: Exception) {
                Log.e(TAG, "Cleaning old shopping-list checks failed", e)
            }
        }
        if (BuildConfig.DEBUG) {
            // Debug builds only: confirms the app can reach the Supabase project (#49).
            applicationScope.launch {
                SupabaseProvider.checkConnection()
                    .onSuccess { Log.i(TAG, "Supabase reachable, user id $it") }
                    .onFailure { Log.w(TAG, "Supabase check failed", it) }
            }
        }
    }

    private companion object {
        const val TAG = "SpoonfulApplication"
        const val OLD_CHECKS_DAYS = 30L
    }
}
