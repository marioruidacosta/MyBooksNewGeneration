package com.mcosta.mybooks.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/**
 * What the owl dresses for: special days first (Portugal's holidays only in Portugal), else the season. The same rule as the webapp's occasion.ts and the
 * website's docs/occasion.js (their tests share one table of dates); [id] names the owl in every app.
 */
enum class Occasion(val id: String, val greeting: String) {
    CHRISTMAS("christmas", "Merry Christmas, happy reading"),
    THREE_KINGS("three-kings", "Happy Three Kings' Day, happy reading"),
    CARNIVAL("carnival", "Happy Carnival, happy reading"),
    EASTER("easter", "Happy Easter, happy reading"),
    WINTER("winter", "Cosy winter reading"),
    SPRING("spring", "Spring is here, happy reading"),
    SUMMER("summer", "Happy summer reading"),
    AUTUMN("autumn", "Autumn reading weather"),
    NEW_YEAR("new-year", "Happy New Year, happy reading"),
    FREEDOM_DAY("freedom-day", "Happy Freedom Day, happy reading"),
    WORKERS_DAY("workers-day", "Happy Workers' Day, happy reading"),
    CORPUS_CHRISTI("corpus-christi", "Happy Corpus Christi, happy reading"),
    PORTUGAL_DAY("portugal-day", "Happy Portugal Day, happy reading"),
    ASSUMPTION("assumption", "Happy Assumption Day, happy reading"),
    REPUBLIC_DAY("republic-day", "Happy Republic Day, happy reading"),
    ALL_SAINTS("all-saints", "All Saints' Day"),
    RESTORATION_DAY("restoration-day", "Happy Restoration Day, happy reading"),
    IMMACULATE_CONCEPTION("immaculate-conception", "Immaculate Conception Day"),
}

/** Portugal's time zones: the mainland, Madeira and the Azores. */
val PORTUGUESE_ZONES = listOf("Europe/Lisbon", "Atlantic/Madeira", "Atlantic/Azores")

fun isPortugueseTimeZone(zone: String): Boolean = zone in PORTUGUESE_ZONES

/** Portugal's national holidays on fixed dates (month to day); Good Friday and Easter keep the Easter owl. */
private val PORTUGUESE_HOLIDAYS = mapOf(
    (4 to 25) to Occasion.FREEDOM_DAY, (5 to 1) to Occasion.WORKERS_DAY, (6 to 10) to Occasion.PORTUGAL_DAY,
    (8 to 15) to Occasion.ASSUMPTION, (10 to 5) to Occasion.REPUBLIC_DAY, (11 to 1) to Occasion.ALL_SAINTS,
    (12 to 1) to Occasion.RESTORATION_DAY, (12 to 8) to Occasion.IMMACULATE_CONCEPTION,
)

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

/** What the owl wears on [date], in the south when [southern], with Portugal's holidays when [portugal]. */
fun occasionOn(date: LocalDate, southern: Boolean, portugal: Boolean = false): Occasion {
    val month = date.month.number
    if ((month == 12 && date.day == 31) || (month == 1 && date.day == 1)) return Occasion.NEW_YEAR
    val fromEaster = (date.toEpochDays() - easterSunday(date.year).toEpochDays()).toInt()
    if (fromEaster in -2..1) return Occasion.EASTER
    if (portugal) {
        PORTUGUESE_HOLIDAYS[month to date.day]?.let { return it }
        if (fromEaster == 60) return Occasion.CORPUS_CHRISTI
    }
    if (month == 12) return Occasion.CHRISTMAS
    if (month == 1 && date.day <= 6) return Occasion.THREE_KINGS
    if (fromEaster in -50..-47) return Occasion.CARNIVAL
    val season = (month % 12) / 3
    return SEASONS[if (southern) (season + 2) % 4 else season]
}

/** What the owl wears now, on this device. */
fun currentOccasion(): Occasion {
    val zone = TimeZone.currentSystemDefault()
    return occasionOn(Clock.System.todayIn(zone), isSouthernTimeZone(zone.id), isPortugueseTimeZone(zone.id))
}
