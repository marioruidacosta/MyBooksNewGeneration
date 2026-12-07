package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The same table as the webapp's occasion.test.ts: both apps dress the owl on the same days. */
class OccasionTest {
    private fun on(date: String, southern: Boolean = false) = occasionOn(LocalDate.parse(date), southern)

    @Test
    fun easterFollowsTheChurchCalendar() {
        for (sunday in listOf("2000-04-23", "2019-04-21", "2024-03-31", "2025-04-20", "2026-04-05", "2027-03-28", "2038-04-25")) {
            val d = LocalDate.parse(sunday)
            assertEquals(d, easterSunday(d.year))
        }
    }

    @Test
    fun specialDaysWinOverTheSeasons() {
        assertEquals(Occasion.AUTUMN, on("2026-11-30"))
        assertEquals(Occasion.CHRISTMAS, on("2026-12-01"))
        assertEquals(Occasion.CHRISTMAS, on("2026-12-31", southern = true))
        assertEquals(Occasion.THREE_KINGS, on("2027-01-01"))
        assertEquals(Occasion.THREE_KINGS, on("2027-01-06", southern = true))
        assertEquals(Occasion.WINTER, on("2027-01-07"))
        // Easter 2026 is 5 April: Carnival from Saturday 14 to Tuesday 17 February, Easter from Friday 3 to Monday 6 April.
        assertEquals(Occasion.WINTER, on("2026-02-13"))
        assertEquals(Occasion.CARNIVAL, on("2026-02-14"))
        assertEquals(Occasion.CARNIVAL, on("2026-02-17", southern = true))
        assertEquals(Occasion.WINTER, on("2026-02-18"))
        assertEquals(Occasion.SPRING, on("2026-04-02"))
        assertEquals(Occasion.EASTER, on("2026-04-03"))
        assertEquals(Occasion.EASTER, on("2026-04-06", southern = true))
        assertEquals(Occasion.SPRING, on("2026-04-07"))
        // Easter 2025 is 20 April: Carnival reaches into March, over spring.
        assertEquals(Occasion.CARNIVAL, on("2025-03-01"))
        assertEquals(Occasion.SPRING, on("2025-03-05"))
    }

    @Test
    fun seasonsFollowWholeMonthsAndFlipInTheSouth() {
        assertEquals(Occasion.SPRING, on("2026-03-10"))
        assertEquals(Occasion.AUTUMN, on("2026-03-10", southern = true))
        assertEquals(Occasion.SUMMER, on("2026-06-01"))
        assertEquals(Occasion.WINTER, on("2026-06-01", southern = true))
        assertEquals(Occasion.SUMMER, on("2026-08-31"))
        assertEquals(Occasion.AUTUMN, on("2026-09-01"))
        assertEquals(Occasion.SPRING, on("2026-11-30", southern = true))
        assertEquals(Occasion.SUMMER, on("2027-01-07", southern = true))
    }

    @Test
    fun theTimeZoneTellsTheHemisphere() {
        for (zone in listOf("America/Sao_Paulo", "America/Argentina/Buenos_Aires", "Australia/Sydney", "Pacific/Auckland",
            "Africa/Johannesburg", "America/Santiago", "Africa/Maputo", "Indian/Mauritius")) {
            assertTrue(isSouthernTimeZone(zone), zone)
        }
        for (zone in listOf("Europe/Lisbon", "Atlantic/Azores", "America/New_York", "Asia/Tokyo", "UTC", "")) {
            assertFalse(isSouthernTimeZone(zone), zone)
        }
    }

    @Test
    fun eachOccasionHasItsIdAndGreeting() {
        assertEquals(
            listOf(
                "christmas" to "Merry Christmas, happy reading",
                "three-kings" to "Happy Three Kings' Day",
                "carnival" to "Happy Carnival!",
                "easter" to "Happy Easter, happy reading",
                "winter" to "Cosy winter reading",
                "spring" to "Spring is here, happy reading",
                "summer" to "Happy summer reading",
                "autumn" to "Autumn reading weather",
            ),
            Occasion.entries.map { it.id to it.greeting },
        )
    }
}
