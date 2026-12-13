package com.university.proiect.mobile.computing.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.university.proiect.mobile.computing.data.local.dao.MealPlanDao
import com.university.proiect.mobile.computing.data.local.dao.RecipeDao
import com.university.proiect.mobile.computing.data.local.dao.ReviewDao
import com.university.proiect.mobile.computing.data.local.dao.ShoppingListDao
import com.university.proiect.mobile.computing.data.local.entity.IngredientEntity
import com.university.proiect.mobile.computing.data.local.entity.PlannedMealEntity
import com.university.proiect.mobile.computing.data.local.entity.RecipeEntity
import com.university.proiect.mobile.computing.data.local.entity.ReviewEntity
import com.university.proiect.mobile.computing.data.local.entity.ShoppingCheckEntity

/**
 * The app's single Room database.
 *
 * Schema changes: see [Migrations] for the rules. In short, bump [DATABASE_VERSION], add a
 * Migration for the new version and commit the new JSON from `app/schemas/`.
 */
@Database(
    entities = [
        RecipeEntity::class,
        IngredientEntity::class,
        PlannedMealEntity::class,
        ShoppingCheckEntity::class,
        ReviewEntity::class
    ],
    version = AppDatabase.DATABASE_VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun recipeDao(): RecipeDao
    abstract fun mealPlanDao(): MealPlanDao
    abstract fun shoppingListDao(): ShoppingListDao
    abstract fun reviewDao(): ReviewDao

    companion object {
        const val DATABASE_VERSION = 4
        const val DATABASE_NAME = "spoonful.db"

        @Volatile
        private var instance: AppDatabase? = null

        /**
         * One instance for the whole app: opening Room is expensive and several instances
         * would not see each other's invalidations (Flows would stop updating).
         *
         * Will move behind Hilt once dependency injection is added (#67).
         */
        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
                .addMigrations(*Migrations.ALL)
                // No fallbackToDestructiveMigration(): a missing migration should crash in
                // development instead of silently wiping the user's recipes and plans.
                .build()
    }
}
