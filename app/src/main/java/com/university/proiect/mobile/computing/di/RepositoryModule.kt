package com.university.proiect.mobile.computing.di

import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.repository.MealPlanRepository
import com.university.proiect.mobile.computing.data.repository.OfflineFirstMealPlanRepository
import com.university.proiect.mobile.computing.data.repository.OfflineFirstRecipeRepository
import com.university.proiect.mobile.computing.data.repository.RecipeRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides @Singleton
    fun provideRecipeRepository(recipeDao: RecipeDao) : RecipeRepository = OfflineFirstRecipeRepository(recipeDao)

    @Provides @Singleton
    fun provideMealPlanRepository(mealPlanDao: MealPlanDao): MealPlanRepository =
        OfflineFirstMealPlanRepository(mealPlanDao)
}