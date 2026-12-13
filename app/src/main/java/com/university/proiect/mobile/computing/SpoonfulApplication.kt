package com.university.proiect.mobile.computing

import android.app.Application
import android.util.Log
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.remote.SupabaseProvider
import com.university.proiect.mobile.computing.data.repository.localEpochDay
import com.university.proiect.mobile.computing.data.seed.StarterRecipeSeeder
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * App-wide setup that must run once per process, before any screen needs data.
 */
@HiltAndroidApp
class SpoonfulApplication : Application() {

    /** Lives as long as the process; for work that must not be cancelled with a screen. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            try {
                val seeded = StarterRecipeSeeder(database.recipeDao()).seedIfEmpty()
                if (seeded) Log.i(TAG, "Inserted starter recipes")
            } catch (e: Exception) {
                // Seeding is a convenience; the app still works with an empty database.
                Log.e(TAG, "Seeding starter recipes failed", e)
            }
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
                    .onFailure { Log.w(TAG, "Supabase not reachable", it) }
            }
        }
    }

    private companion object {
        const val TAG = "SpoonfulApplication"
        const val OLD_CHECKS_DAYS = 30L
    }
}
