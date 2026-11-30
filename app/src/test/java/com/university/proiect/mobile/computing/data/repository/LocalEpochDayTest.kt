package com.university.proiect.mobile.computing.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class LocalEpochDayTest {

    private val bucharest = TimeZone.getTimeZone("Europe/Bucharest") // UTC+2 in December

    @Test
    fun `utc midnight is the start of the day`() {
        // 2026-12-01T00:00:00Z
        assertEquals(20_788L, localEpochDay(1_796_083_200_000L, TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun `local time zone decides the day`() {
        // 2026-11-30T23:30:00Z is already 01:30 on 2026-12-01 in Bucharest.
        val millis = 1_796_081_400_000L
        assertEquals(20_787L, localEpochDay(millis, TimeZone.getTimeZone("UTC")))
        assertEquals(20_788L, localEpochDay(millis, bucharest))
    }
}
