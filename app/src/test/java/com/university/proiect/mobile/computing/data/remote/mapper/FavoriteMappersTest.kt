package com.university.proiect.mobile.computing.data.remote.mapper

import com.university.proiect.mobile.computing.data.remote.RemoteFavorite
import com.university.proiect.mobile.computing.data.remote.dto.FavoriteDto
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteMappersTest {

    @Test
    fun serverRowBecomesRemoteFavorite() {
        val row = FavoriteDto(recipeId = "r1", isFavorite = false, updatedAt = 1_234, userId = "u1")

        assertEquals(RemoteFavorite("r1", isFavorite = false, updatedAt = 1_234), row.toRemoteFavorite())
    }

    @Test
    fun uploadedRowCarriesUserRecipeFlagAndVersion() {
        val row = favoriteDto(userId = "u1", recipeId = "r1", isFavorite = true, updatedAt = 99)

        assertEquals(FavoriteDto(recipeId = "r1", isFavorite = true, updatedAt = 99, userId = "u1"), row)
    }
}
