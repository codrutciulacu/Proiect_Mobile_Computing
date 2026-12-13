package com.university.proiect.mobile.computing.di

import android.content.Context
import com.university.proiect.mobile.computing.data.local.AppDatabase
import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.dao.ShoppingListDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import jakarta.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        AppDatabase.getInstance(context)

    @Provides fun provideRecipeDao(db: AppDatabase): RecipeDao = db.recipeDao()

    @Provides fun provideMealPlanDao(db: AppDatabase): MealPlanDao = db.mealPlanDao()

    @Provides fun provideShoppingListDao(db: AppDatabase): ShoppingListDao = db.shoppingListDao()
}