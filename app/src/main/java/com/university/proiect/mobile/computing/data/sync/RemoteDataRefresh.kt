package com.university.proiect.mobile.computing.data.sync

import androidx.room.withTransaction
import com.university.proiect.mobile.computing.data.auth.RemoteRefresh
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.local.mapper.toEntity
import com.university.proiect.mobile.computing.data.local.mapper.toIngredientEntities
import com.university.proiect.mobile.computing.data.remote.MealPlanRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RecipeRemoteDataSource
import com.university.proiect.mobile.computing.data.remote.RemoteError
import com.university.proiect.mobile.computing.data.remote.RemoteMeal
import com.university.proiect.mobile.computing.data.remote.RemoteRecipe
import com.university.proiect.mobile.computing.data.remote.RemoteResult

/**
 * Downloads the signed-in user's recipes and meal plan from Supabase into Room (#25).
 *
 * Screens keep reading only from Room; they update by themselves when the refresh writes.
 *
 * - Everything is downloaded on every run (`since = 0`), not only the rows changed since the
 *   last run: `updated_at` comes from the clock of the phone that made the change, so a change
 *   uploaded late by a phone that was offline has an old `updated_at` and a "changed since my
 *   last refresh" filter would miss it. The data of one user is small.
 * - Both lists are downloaded first. If either download fails, Room is not touched and
 *   [RemoteRefreshException] is thrown, so the sync worker (#27) retries later.
 * - Both lists are then written in one transaction ([DownloadedDataWriter]): the screens never
 *   see recipes from the new download next to meals from the old one.
 * - Local changes not uploaded yet are never overwritten, and favorites stay as they are
 *   (they are downloaded right after this, by FavoritesRefresh, #59).
 */
class RemoteDataRefresh(
    private val recipes: RecipeRemoteDataSource,
    private val meals: MealPlanRemoteDataSource,
    private val writer: DownloadedDataWriter
) : RemoteRefresh {

    override suspend fun refreshFromRemote() {
        refresh()
    }

    /** One refresh; returns how many rows changed in Room. */
    suspend fun refresh(): RefreshSummary {
        val downloadedRecipes = recipes.fetchRecipesChangedSince(0).valueOrThrow("recipes")
        val downloadedMeals = meals.fetchMealsChangedSince(0).valueOrThrow("meal plan")
        return writer.write(downloadedRecipes, downloadedMeals)
    }

    private fun <T> RemoteResult<T>.valueOrThrow(what: String): T = when (this) {
        is RemoteResult.Success -> value
        is RemoteResult.Failure -> throw RemoteRefreshException(what, error)
    }
}

/** How many downloaded rows changed Room in one refresh. */
data class RefreshSummary(val recipesChanged: Int, val mealsChanged: Int)

/** A download failed; Room was not changed. */
class RemoteRefreshException(what: String, val error: RemoteError) :
    Exception("Downloading the $what failed: $error")

/** Writes downloaded rows into Room. An interface so [RemoteDataRefresh] is tested without Room. */
fun interface DownloadedDataWriter {
    suspend fun write(recipes: List<RemoteRecipe>, meals: List<RemoteMeal>): RefreshSummary
}

/**
 * [DownloadedDataWriter] backed by Room. The rules for each row are in
 * RecipeDao.applyDownloadedRecipe and MealPlanDao.applyDownloadedMeal.
 *
 * Recipes go first, because a meal needs its recipe. Meal deletions go before the other meals,
 * so a meal that replaced a deleted one in the same slot finds the slot free.
 */
class RoomDownloadedDataWriter(private val database: AppDatabase) : DownloadedDataWriter {

    override suspend fun write(recipes: List<RemoteRecipe>, meals: List<RemoteMeal>): RefreshSummary =
        database.withTransaction {
            val recipeDao = database.recipeDao()
            val mealPlanDao = database.mealPlanDao()
            val recipesChanged = recipes.count { remote ->
                recipeDao.applyDownloadedRecipe(
                    id = remote.id,
                    serverVersion = remote.updatedAt,
                    serverCopy = remote.recipe?.toEntity(updatedAt = remote.updatedAt),
                    serverIngredients = remote.recipe?.toIngredientEntities().orEmpty()
                )
            }
            val mealsChanged = meals.sortedBy { !it.isDeleted }.count { remote ->
                mealPlanDao.applyDownloadedMeal(
                    id = remote.id,
                    serverVersion = remote.updatedAt,
                    serverCopy = remote.meal?.toEntity(updatedAt = remote.updatedAt)
                )
            }
            RefreshSummary(recipesChanged, mealsChanged)
        }
}
