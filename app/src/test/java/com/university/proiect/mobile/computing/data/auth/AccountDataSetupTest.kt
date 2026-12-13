package com.university.proiect.mobile.computing.data.auth

import com.university.proiect.mobile.computing.data.remote.RecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import com.university.proiect.mobile.computing.data.remote.RemoteResult
import com.university.proiect.mobile.computing.data.remote.UploadOutcome
import com.university.proiect.mobile.computing.model.Recipe
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountDataSetupTest {

    private class FakeRecipeRemote(var result: RemoteResult<List<RemoteRecipe>>) : RecipeRemoteDataSource {
        var fetches = 0
        override suspend fun fetchRecipesChangedSince(sinceMillis: Long): RemoteResult<List<RemoteRecipe>> {
            fetches++
            return result
        }
        override suspend fun fetchRecipe(id: String): RemoteResult<RemoteRecipe?> = error("not used")
        override suspend fun upsertRecipe(recipe: Recipe, updatedAt: Long): RemoteResult<UploadOutcome> = error("not used")
        override suspend fun deleteRecipe(id: String, updatedAt: Long): RemoteResult<UploadOutcome> = error("not used")
    }

    private class FakeLastUserStore(var value: String? = null) : LastUserStore {
        override fun get() = value
        override fun set(userId: String) {
            value = userId
        }
    }

    private val calls = mutableListOf<String>()
    private val lastUser = FakeLastUserStore()
    private var hasLocal = false

    private fun setup(hasLocal: Boolean, remote: FakeRecipeRemote): AccountDataSetup {
        this.hasLocal = hasLocal
        return AccountDataSetup(
            lastUser = lastUser,
            clearLocalData = {
                calls += "clear"
                this.hasLocal = false
            },
            hasLocalRecipes = { this.hasLocal },
            recipeRemote = remote,
            seedStarterRecipes = { calls += "seed" },
            remoteRefresh = { calls += "refresh" }
        )
    }

    private val deletedRecipeOnServer = RemoteRecipe(id = "r1", updatedAt = 1L, recipe = null)

    @Test
    fun localRecipes_nothingHappens_andServerIsNotAsked() = runTest {
        val remote = FakeRecipeRemote(RemoteResult.Success(emptyList()))
        assertEquals(AccountDataSetup.Outcome.ALREADY_HAS_DATA, setup(true, remote).run("user-1"))
        assertEquals(0, remote.fetches)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun newAccount_getsStarterRecipes() = runTest {
        val remote = FakeRecipeRemote(RemoteResult.Success(emptyList()))
        assertEquals(AccountDataSetup.Outcome.SEEDED_NEW_ACCOUNT, setup(false, remote).run("user-1"))
        assertEquals(listOf("seed"), calls)
    }

    @Test
    fun knownAccountOnNewPhone_downloads_insteadOfSeeding() = runTest {
        // Even a deleted recipe means the account was used before.
        val remote = FakeRecipeRemote(RemoteResult.Success(listOf(deletedRecipeOnServer)))
        assertEquals(AccountDataSetup.Outcome.DOWNLOADED, setup(false, remote).run("user-1"))
        assertEquals(listOf("refresh"), calls)
    }

    @Test
    fun offline_doesNothing_soItCanTryAgainLater() = runTest {
        val remote = FakeRecipeRemote(RemoteResult.Failure(RemoteError.NoNetwork))
        assertEquals(AccountDataSetup.Outcome.TRY_LATER, setup(false, remote).run("user-1"))
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun firstSignInWithThisFeature_keepsLocalData_andRemembersUser() = runTest {
        val remote = FakeRecipeRemote(RemoteResult.Success(emptyList()))
        assertEquals(AccountDataSetup.Outcome.ALREADY_HAS_DATA, setup(true, remote).run("user-1"))
        assertEquals(emptyList<String>(), calls)
        assertEquals("user-1", lastUser.value)
    }

    @Test
    fun sameUserAgain_keepsLocalData() = runTest {
        lastUser.value = "user-1"
        val remote = FakeRecipeRemote(RemoteResult.Success(emptyList()))
        assertEquals(AccountDataSetup.Outcome.ALREADY_HAS_DATA, setup(true, remote).run("user-1"))
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun otherUser_clearsTheOldData_thenSetsUpTheNewAccount() = runTest {
        lastUser.value = "user-1"
        val remote = FakeRecipeRemote(RemoteResult.Success(emptyList()))
        assertEquals(AccountDataSetup.Outcome.SEEDED_NEW_ACCOUNT, setup(true, remote).run("user-2"))
        assertEquals(listOf("clear", "seed"), calls)
        assertEquals("user-2", lastUser.value)
    }

    @Test
    fun offlineStartWithExpiredSession_doesNotCheckTheUser() = runTest {
        lastUser.value = "user-1"
        val remote = FakeRecipeRemote(RemoteResult.Success(emptyList()))
        assertEquals(AccountDataSetup.Outcome.ALREADY_HAS_DATA, setup(true, remote).run(null))
        assertEquals(emptyList<String>(), calls)
        assertEquals("user-1", lastUser.value)
    }
}
