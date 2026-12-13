package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.data.remote.dto.MealPlanEntryDto
import com.university.proiect.mobile.computing.data.remote.mapper.toDto
import com.university.proiect.mobile.computing.data.remote.mapper.toRemoteMeal
import com.university.proiect.mobile.computing.model.PlannedMeal
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.Serializable

/** [MealPlanRemoteDataSource] on the Supabase table `meal_plan_entries` (#23). */
class SupabaseMealPlanRemoteDataSource(
    private val client: SupabaseClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : MealPlanRemoteDataSource {

    override suspend fun fetchMealsChangedSince(sinceMillis: Long): RemoteResult<List<RemoteMeal>> =
        client.callAsUser(ioDispatcher) { userId ->
            client.from(MEALS).select {
                filter {
                    eq("owner_id", userId)
                    gt("updated_at", sinceMillis)
                }
                order("updated_at", Order.ASCENDING)
            }.decodeList<MealPlanEntryDto>().map { it.toRemoteMeal() }
        }

    override suspend fun fetchMeal(id: String): RemoteResult<RemoteMeal?> =
        client.callAsUser(ioDispatcher) { findMealRow(id)?.toRemoteMeal() }

    override suspend fun upsertMeal(meal: PlannedMeal, updatedAt: Long): RemoteResult<UploadOutcome> {
        val result = client.callAsUser(ioDispatcher) {
            val saved = client.from(MEALS).upsert(meal.toDto(updatedAt)) {
                defaultToNull = false
                select()
            }.decodeList<MealPlanEntryDto>()
            if (saved.isNotEmpty()) UploadOutcome.SAVED else UploadOutcome.SERVER_IS_NEWER
        }
        // RLS only accepts meals that point to one of the user's recipes on the server, so a
        // recipe that is not uploaded yet shows up as Forbidden. Report it as MissingReference,
        // which the sync worker can retry after the recipe is uploaded.
        if (result is RemoteResult.Failure && result.error == RemoteError.Forbidden &&
            !isOwnRecipeOnServer(meal.recipeId)
        ) {
            return RemoteResult.Failure(RemoteError.MissingReference)
        }
        return result
    }

    override suspend fun deleteMeal(id: String, updatedAt: Long): RemoteResult<UploadOutcome> =
        client.callAsUser(ioDispatcher) {
            val changed = client.from(MEALS).update({
                set("is_deleted", true)
                set("updated_at", updatedAt)
            }) {
                select()
                filter { eq("id", id) }
            }.decodeList<MealPlanEntryDto>()

            when {
                changed.isNotEmpty() -> UploadOutcome.SAVED
                findMealRow(id) == null -> UploadOutcome.NOT_ON_SERVER
                else -> UploadOutcome.SERVER_IS_NEWER
            }
        }

    private suspend fun findMealRow(id: String): MealPlanEntryDto? =
        client.from(MEALS).select { filter { eq("id", id) } }
            .decodeSingleOrNull<MealPlanEntryDto>()

    /** False also when the check itself fails, so the upload is treated as retryable. */
    private suspend fun isOwnRecipeOnServer(recipeId: String): Boolean {
        val check = client.callAsUser(ioDispatcher) { userId ->
            client.from(RECIPES).select(Columns.raw("id")) {
                filter {
                    eq("id", recipeId)
                    eq("owner_id", userId)
                }
            }.decodeList<IdRow>().isNotEmpty()
        }
        return check is RemoteResult.Success && check.value
    }

    @Serializable
    private data class IdRow(val id: String)

    private companion object {
        const val MEALS = "meal_plan_entries"
        const val RECIPES = "recipes"
    }
}
