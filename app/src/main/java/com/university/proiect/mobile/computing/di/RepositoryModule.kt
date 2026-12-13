package com.university.proiect.mobile.computing.di

import android.content.Context
import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.dao.ShoppingListDao
import com.university.proiect.mobile.computing.data.repository.MealPlanRepository
import com.university.proiect.mobile.computing.data.repository.OfflineFirstMealPlanRepository
import com.university.proiect.mobile.computing.data.repository.OfflineFirstRecipeRepository
import com.university.proiect.mobile.computing.data.repository.OfflineFirstShoppingListRepository
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import com.university.proiect.mobile.computing.data.repository.ShoppingListRepository
import com.university.proiect.mobile.computing.data.sync.SyncWorker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    /** Every local recipe or planner write asks for a background upload (#28). */
    @Provides @Singleton
    fun provideRecipeRepository(
        recipeDao: RecipeDao,
        @ApplicationContext context: Context
    ): RecipeRepository =
        OfflineFirstRecipeRepository(recipeDao, requestSync = { SyncWorker.enqueue(context) })

    @Provides @Singleton
    fun provideMealPlanRepository(
        mealPlanDao: MealPlanDao,
        @ApplicationContext context: Context
    ): MealPlanRepository =
        OfflineFirstMealPlanRepository(mealPlanDao, requestSync = { SyncWorker.enqueue(context) })

    @Provides @Singleton
    fun provideShoppingListRepository(shoppingListDao: ShoppingListDao): ShoppingListRepository =
        OfflineFirstShoppingListRepository(shoppingListDao)
}