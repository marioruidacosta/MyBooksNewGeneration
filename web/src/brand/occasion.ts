import { OWL_FACE_SEASONAL_SVG, OWL_READING_SEASONAL_SVG } from './owl'

/**
 * What the owl dresses for: special days first, else the season. The same rule as the Android app's Occasion.kt and
 * the website's docs/occasion.js (their tests share one table of dates).
 */
export type Occasion = keyof typeof OWL_FACE_SEASONAL_SVG

export const OCCASIONS: readonly Occasion[] = ['christmas', 'three-kings', 'carnival', 'easter', 'winter', 'spring', 'summer', 'autumn']

/** The line under the launch intro. */
export const GREETING: Record<Occasion, string> = {
  christmas: 'Merry Christmas, happy reading',
  'three-kings': "Happy Three Kings' Day",
  carnival: 'Happy Carnival!',
  easter: 'Happy Easter, happy reading',
  winter: 'Cosy winter reading',
  spring: 'Spring is here, happy reading',
  summer: 'Happy summer reading',
  autumn: 'Autumn reading weather',
}

/** Time zones south of the equator, where the seasons are the other way round. */
export const SOUTHERN_PREFIXES: readonly string[] = ['Australia/', 'Antarctica/', 'America/Argentina/']
export const SOUTHERN_ZONES: readonly string[] = [
  'Pacific/Auckland', 'Pacific/Chatham', 'Pacific/Fiji', 'Pacific/Tongatapu', 'Pacific/Noumea', 'Pacific/Port_Moresby',
  'Pacific/Efate', 'Pacific/Apia', 'Pacific/Tahiti', 'Pacific/Rarotonga', 'Pacific/Easter', 'Pacific/Norfolk',
  'America/Sao_Paulo', 'America/Bahia', 'America/Recife', 'America/Maceio', 'America/Fortaleza', 'America/Belem',
  'America/Manaus', 'America/Cuiaba', 'America/Campo_Grande', 'America/Porto_Velho', 'America/Rio_Branco',
  'America/Araguaina', 'America/Santarem', 'America/Noronha', 'America/Eirunepe', 'America/Buenos_Aires',
  'America/Santiago', 'America/Punta_Arenas', 'America/Montevideo', 'America/Asuncion', 'America/La_Paz', 'America/Lima',
  'Africa/Johannesburg', 'Africa/Maputo', 'Africa/Harare', 'Africa/Lusaka', 'Africa/Windhoek', 'Africa/Gaborone',
  'Africa/Maseru', 'Africa/Mbabane', 'Africa/Blantyre', 'Africa/Lubumbashi', 'Africa/Luanda', 'Africa/Dar_es_Salaam',
  'Africa/Kinshasa', 'Africa/Bujumbura', 'Africa/Kigali', 'Indian/Mauritius', 'Indian/Reunion', 'Indian/Antananarivo',
  'Indian/Mayotte', 'Indian/Comoro', 'Atlantic/Stanley', 'Atlantic/South_Georgia', 'Atlantic/St_Helena',
]

export function isSouthernTimeZone(zone: string): boolean {
  return SOUTHERN_ZONES.includes(zone) || SOUTHERN_PREFIXES.some((p) => zone.startsWith(p))
}

/** Easter Sunday of [year] (the Gregorian computus). */
export function easterSunday(year: number): { month: number; day: number } {
  const a = year % 19, b = Math.floor(year / 100), c = year % 100
  const d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3)
  const h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4
  const l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451)
  const n = h + l - 7 * m + 114
  return { month: Math.floor(n / 31), day: (n % 31) + 1 }
}

const SEASONS: readonly Occasion[] = ['winter', 'spring', 'summer', 'autumn']

/** What the owl wears on [date] (its local day), in the south when [southern]. */
export function occasionOn(date: Date, southern: boolean): Occasion {
  const year = date.getFullYear(), month = date.getMonth() + 1, day = date.getDate()
  if (month === 12) return 'christmas'
  if (month === 1 && day <= 6) return 'three-kings'
  const dayNumber = (m: number, d: number) => Date.UTC(year, m - 1, d) / 86_400_000
  const easter = easterSunday(year)
  const fromEaster = dayNumber(month, day) - dayNumber(easter.month, easter.day)
  if (fromEaster >= -50 && fromEaster <= -47) return 'carnival'
  if (fromEaster >= -2 && fromEaster <= 1) return 'easter'
  const season = Math.floor((month % 12) / 3)
  return SEASONS[southern ? (season + 2) % 4 : season]
}

/** What the owl wears now, on this device. */
export function currentOccasion(now: Date = new Date()): Occasion {
  let zone = ''
  try {
    zone = Intl.DateTimeFormat().resolvedOptions().timeZone
  } catch {
    // No time zone known: the north's seasons.
  }
  return occasionOn(now, isSouthernTimeZone(zone))
}

/** The owl's face dressed for [occasion]. */
export const seasonalOwlSvg = (occasion: Occasion): string => OWL_FACE_SEASONAL_SVG[occasion]

/** The reading owl, with its book, dressed for [occasion]: sign-in. */
export const seasonalReadingOwlSvg = (occasion: Occasion): string => OWL_READING_SEASONAL_SVG[occasion]
