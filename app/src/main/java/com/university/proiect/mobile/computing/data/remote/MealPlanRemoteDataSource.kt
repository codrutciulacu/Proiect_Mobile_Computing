package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.model.PlannedMeal

/**
 * Meal-plan operations on the remote tier (#23). Like [RecipeRemoteDataSource], every call
 * returns a [RemoteResult] instead of throwing.
 */
interface MealPlanRemoteDataSource {

    /** The signed-in user's planned meals changed after [sinceMillis], deleted ones included. */
    suspend fun fetchMealsChangedSince(sinceMillis: Long): RemoteResult<List<RemoteMeal>>

    /** One planned meal, or null if it is not on the server. */
    suspend fun fetchMeal(id: String): RemoteResult<RemoteMeal?>

    /**
     * Uploads [meal] with version [updatedAt].
     * Fails with [RemoteError.MissingReference] when its recipe is not on the server yet
     * (upload the recipe first), and with [RemoteError.Conflict] when another meal already
     * uses that day and slot on the server.
     */
    suspend fun upsertMeal(meal: PlannedMeal, updatedAt: Long): RemoteResult<UploadOutcome>

    /** Soft-deletes the planned meal on the server with version [updatedAt]. */
    suspend fun deleteMeal(id: String, updatedAt: Long): RemoteResult<UploadOutcome>
}
