package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/**
 * What the owl dresses for: special days first, else the season. The same rule as the webapp's occasion.ts and the
 * website's docs/occasion.js (their tests share one table of dates); [id] names the owl in every app.
 */
enum class Occasion(val id: String, val greeting: String) {
    CHRISTMAS("christmas", "Merry Christmas, happy reading"),
    THREE_KINGS("three-kings", "Happy Three Kings' Day"),
    CARNIVAL("carnival", "Happy Carnival!"),
    EASTER("easter", "Happy Easter, happy reading"),
    WINTER("winter", "Cosy winter reading"),
    SPRING("spring", "Spring is here, happy reading"),
    SUMMER("summer", "Happy summer reading"),
    AUTUMN("autumn", "Autumn reading weather"),
}

/** Time zones south of the equator, where the seasons are the other way round. */
val SOUTHERN_PREFIXES = listOf("Australia/", "Antarctica/", "America/Argentina/")
val SOUTHERN_ZONES = setOf(
    "Pacific/Auckland", "Pacific/Chatham", "Pacific/Fiji", "Pacific/Tongatapu", "Pacific/Noumea", "Pacific/Port_Moresby",
    "Pacific/Efate", "Pacific/Apia", "Pacific/Tahiti", "Pacific/Rarotonga", "Pacific/Easter", "Pacific/Norfolk",
    "America/Sao_Paulo", "America/Bahia", "America/Recife", "America/Maceio", "America/Fortaleza", "America/Belem",
    "America/Manaus", "America/Cuiaba", "America/Campo_Grande", "America/Porto_Velho", "America/Rio_Branco",
    "America/Araguaina", "America/Santarem", "America/Noronha", "America/Eirunepe", "America/Buenos_Aires",
    "America/Santiago", "America/Punta_Arenas", "America/Montevideo", "America/Asuncion", "America/La_Paz", "America/Lima",
    "Africa/Johannesburg", "Africa/Maputo", "Africa/Harare", "Africa/Lusaka", "Africa/Windhoek", "Africa/Gaborone",
    "Africa/Maseru", "Africa/Mbabane", "Africa/Blantyre", "Africa/Lubumbashi", "Africa/Luanda", "Africa/Dar_es_Salaam",
    "Africa/Kinshasa", "Africa/Bujumbura", "Africa/Kigali", "Indian/Mauritius", "Indian/Reunion", "Indian/Antananarivo",
    "Indian/Mayotte", "Indian/Comoro", "Atlantic/Stanley", "Atlantic/South_Georgia", "Atlantic/St_Helena",
)

fun isSouthernTimeZone(zone: String): Boolean = zone in SOUTHERN_ZONES || SOUTHERN_PREFIXES.any { zone.startsWith(it) }

/** Easter Sunday of [year] (the Gregorian computus). */
fun easterSunday(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val d = b / 4
    val e = b % 4
    val f = (b + 8) / 25
    val g = (b - f + 1) / 3
    val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4
    val k = c % 4
    val l = (32 + 2 * e + 2 * i - h - k) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val n = h + l - 7 * m + 114
    return LocalDate(year, n / 31, n % 31 + 1)
}

private val SEASONS = listOf(Occasion.WINTER, Occasion.SPRING, Occasion.SUMMER, Occasion.AUTUMN)

/** What the owl wears on [date], in the south when [southern]. */
fun occasionOn(date: LocalDate, southern: Boolean): Occasion {
    val month = date.month.number
    if (month == 12) return Occasion.CHRISTMAS
    if (month == 1 && date.day <= 6) return Occasion.THREE_KINGS
    val fromEaster = (date.toEpochDays() - easterSunday(date.year).toEpochDays()).toInt()
    if (fromEaster in -50..-47) return Occasion.CARNIVAL
    if (fromEaster in -2..1) return Occasion.EASTER
    val season = (month % 12) / 3
    return SEASONS[if (southern) (season + 2) % 4 else season]
}

/** What the owl wears now, on this device. */
fun currentOccasion(): Occasion {
    val zone = TimeZone.currentSystemDefault()
    return occasionOn(Clock.System.todayIn(zone), isSouthernTimeZone(zone.id))
}
