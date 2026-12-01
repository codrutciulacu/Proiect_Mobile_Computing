package com.university.proiect.mobile.computing.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class LikePatternTest {

    @Test
    fun `plain text becomes a contains pattern`() {
        assertEquals("%pasta%", "pasta".toLikePattern())
    }

    @Test
    fun `surrounding spaces are ignored`() {
        assertEquals("%pasta%", "  pasta ".toLikePattern())
    }

    @Test
    fun `blank text matches everything`() {
        assertEquals("%%", "   ".toLikePattern())
    }

    @Test
    fun `like wildcards in user text are escaped`() {
        assertEquals("%50\\%%", "50%".toLikePattern())
        assertEquals("%a\\_b%", "a_b".toLikePattern())
        assertEquals("%a\\\\b%", "a\\b".toLikePattern())
    }
}
