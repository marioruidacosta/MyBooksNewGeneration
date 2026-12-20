package com.mcosta.mybooks.brainshelf.game

import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class DaysTest {
    @Test fun `today is utc`() {
        // 23:30 the day before at UTC-2
        assertEquals("2026-12-15", Days.todayUtc(Instant.parse("2026-12-15T01:30:00Z")))
    }

    @Test fun `next trio at midnight utc`() {
        assertEquals(Instant.parse("2026-12-16T00:00:00Z"), Days.nextTrioAt(Instant.parse("2026-12-15T23:59:59Z")))
    }

    @Test fun `past days stop at the first day`() {
        assertEquals(listOf("2026-12-13", "2026-12-12"), Days.pastDays("2026-12-14"))
    }

    @Test fun `no past days on the first day`() {
        assertEquals(emptyList(), Days.pastDays("2026-12-12"))
    }

    @Test fun `give-up answer appears at ten past midnight utc`() {
        assertEquals(Instant.parse("2026-12-15T00:10:00Z"), Days.revealAt("2026-12-14"))
    }

    @Test fun `rollover crosses a month and a year boundary`() {
        assertEquals(Instant.parse("2027-01-01T00:00:00Z"), Days.nextTrioAt(Instant.parse("2026-12-31T23:59:59Z")))
        assertEquals(Instant.parse("2027-03-01T00:00:00Z"), Days.nextTrioAt(Instant.parse("2027-02-28T12:00:00Z")))
        assertEquals(Instant.parse("2027-01-01T00:10:00Z"), Days.revealAt("2026-12-31"))
        assertEquals(Instant.parse("2027-03-01T00:10:00Z"), Days.revealAt("2027-02-28"))
    }

    @Test fun `weekday label is english`() {
        assertEquals("Saturday", Days.weekdayLabel("2026-12-12"))
        assertEquals("Monday", Days.weekdayLabel("2026-12-14"))
    }
}
