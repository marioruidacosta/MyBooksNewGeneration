package com.mcosta.mybooks.brainshelf.game

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Day maths. The day always changes at 00:00 UTC, whatever the phone's zone. */
object Days {
    const val FIRST_DAY = "2026-12-12"

    fun todayUtc(now: Instant): String = now.toLocalDateTime(TimeZone.UTC).date.toString()

    fun nextTrioAt(now: Instant): Instant =
        now.toLocalDateTime(TimeZone.UTC).date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC)

    /** Yesterday back to [FIRST_DAY], newest first. */
    fun pastDays(today: String): List<String> {
        val first = LocalDate.parse(FIRST_DAY)
        val days = ArrayList<String>()
        var d = LocalDate.parse(today).minus(1, DateTimeUnit.DAY)
        while (d >= first) {
            days.add(d.toString())
            d = d.minus(1, DateTimeUnit.DAY)
        }
        return days
    }

    /** When a give-up answer appears: 00:10 UTC the day after [date]. */
    fun revealAt(date: String): Instant =
        LocalDate.parse(date).plus(1, DateTimeUnit.DAY).atStartOfDayIn(TimeZone.UTC) + 10.minutes

    fun weekdayLabel(date: String): String =
        LocalDate.parse(date).dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
}
