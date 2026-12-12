package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The same table as the webapp's occasion.test.ts: both apps dress the owl on the same days. */
class OccasionTest {
    private fun on(date: String, southern: Boolean = false, portugal: Boolean = false) =
        occasionOn(LocalDate.parse(date), southern, portugal)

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
        assertEquals(Occasion.CHRISTMAS, on("2026-12-30", southern = true))
        assertEquals(Occasion.THREE_KINGS, on("2027-01-02"))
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
    fun theNewYearIsEverywhere() {
        assertEquals(Occasion.CHRISTMAS, on("2026-12-30"))
        assertEquals(Occasion.NEW_YEAR, on("2026-12-31"))
        assertEquals(Occasion.NEW_YEAR, on("2026-12-31", portugal = true))
        assertEquals(Occasion.NEW_YEAR, on("2027-01-01", southern = true))
        assertEquals(Occasion.THREE_KINGS, on("2027-01-02"))
    }

    @Test
    fun portugueseHolidaysOnlyInPortugal() {
        val days = listOf(
            "2026-04-25" to Occasion.FREEDOM_DAY, "2026-05-01" to Occasion.WORKERS_DAY,
            // Corpus Christi is 60 days after Easter: 4 June 2026, 27 May 2027.
            "2026-06-04" to Occasion.CORPUS_CHRISTI, "2027-05-27" to Occasion.CORPUS_CHRISTI,
            "2026-06-10" to Occasion.PORTUGAL_DAY, "2026-08-15" to Occasion.ASSUMPTION, "2026-10-05" to Occasion.REPUBLIC_DAY,
            "2026-11-01" to Occasion.ALL_SAINTS, "2026-12-01" to Occasion.RESTORATION_DAY,
            "2026-12-08" to Occasion.IMMACULATE_CONCEPTION,
        )
        for ((date, occasion) in days) assertEquals(occasion, on(date, portugal = true), date)
        // Around them, and away from Portugal, the usual owl.
        assertEquals(Occasion.CHRISTMAS, on("2026-12-02", portugal = true))
        assertEquals(Occasion.CHRISTMAS, on("2026-12-09", portugal = true))
        assertEquals(Occasion.SUMMER, on("2026-06-05", portugal = true))
        assertEquals(Occasion.SPRING, on("2026-04-25"))
        assertEquals(Occasion.SUMMER, on("2026-06-04"))
        assertEquals(Occasion.CHRISTMAS, on("2026-12-08"))
        // Easter weekend keeps its owl (Easter 2038 is 25 April); Portugal Day wins when Corpus Christi falls on it (2004).
        assertEquals(Occasion.EASTER, on("2038-04-25", portugal = true))
        assertEquals(Occasion.PORTUGAL_DAY, on("2004-06-10", portugal = true))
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
    fun theTimeZoneTellsPortugal() {
        for (zone in listOf("Europe/Lisbon", "Atlantic/Madeira", "Atlantic/Azores")) assertTrue(isPortugueseTimeZone(zone), zone)
        for (zone in listOf("Europe/Madrid", "America/Sao_Paulo", "Atlantic/Canary", "UTC", "")) {
            assertFalse(isPortugueseTimeZone(zone), zone)
        }
    }

    @Test
    fun eachOccasionHasItsIdAndGreeting() {
        assertEquals(
            listOf(
                "christmas" to "Merry Christmas, happy reading",
                "three-kings" to "Happy Three Kings' Day, happy reading",
                "carnival" to "Happy Carnival, happy reading",
                "easter" to "Happy Easter, happy reading",
                "winter" to "Cosy winter reading",
                "spring" to "Spring is here, happy reading",
                "summer" to "Happy summer reading",
                "autumn" to "Autumn reading weather",
                "new-year" to "Happy New Year, happy reading",
                "freedom-day" to "Happy Freedom Day, happy reading",
                "workers-day" to "Happy Workers' Day, happy reading",
                "corpus-christi" to "Happy Corpus Christi, happy reading",
                "portugal-day" to "Happy Portugal Day, happy reading",
                "assumption" to "Happy Assumption Day, happy reading",
                "republic-day" to "Happy Republic Day, happy reading",
                "all-saints" to "All Saints' Day",
                "restoration-day" to "Happy Restoration Day, happy reading",
                "immaculate-conception" to "Immaculate Conception Day",
            ),
            Occasion.entries.map { it.id to it.greeting },
        )
    }
}
