import { OWL_FACE_SEASONAL_SVG, OWL_READING_SEASONAL_SVG } from './owl'

/**
 * What the owl dresses for: special days first (Portugal's holidays only in Portugal), else the season. The same rule as the Android app's Occasion.kt and
 * the website's docs/occasion.js (their tests share one table of dates).
 */
export type Occasion = keyof typeof OWL_FACE_SEASONAL_SVG

export const OCCASIONS: readonly Occasion[] = [
  'christmas', 'three-kings', 'carnival', 'easter', 'winter', 'spring', 'summer', 'autumn', 'new-year', 'freedom-day',
  'workers-day', 'corpus-christi', 'portugal-day', 'assumption', 'republic-day', 'all-saints', 'restoration-day',
  'immaculate-conception',
]

/** The line under the launch intro. */
export const GREETING: Record<Occasion, string> = {
  christmas: 'Merry Christmas, happy reading',
  'three-kings': "Happy Three Kings' Day, happy reading",
  carnival: 'Happy Carnival, happy reading',
  easter: 'Happy Easter, happy reading',
  winter: 'Cosy winter reading',
  spring: 'Spring is here, happy reading',
  summer: 'Happy summer reading',
  autumn: 'Autumn reading weather',
  'new-year': 'Happy New Year, happy reading',
  'freedom-day': 'Happy Freedom Day, happy reading',
  'workers-day': "Happy Workers' Day, happy reading",
  'corpus-christi': 'Happy Corpus Christi, happy reading',
  'portugal-day': 'Happy Portugal Day, happy reading',
  assumption: 'Happy Assumption Day, happy reading',
  'republic-day': 'Happy Republic Day, happy reading',
  'all-saints': "All Saints' Day",
  'restoration-day': 'Happy Restoration Day, happy reading',
  'immaculate-conception': 'Immaculate Conception Day',
}

/** Portugal's time zones: the mainland, Madeira and the Azores. */
export const PORTUGUESE_ZONES: readonly string[] = ['Europe/Lisbon', 'Atlantic/Madeira', 'Atlantic/Azores']

export const isPortugueseTimeZone = (zone: string): boolean => PORTUGUESE_ZONES.includes(zone)

/** Portugal's national holidays on fixed dates ("month-day"); Good Friday and Easter keep the Easter owl. */
const PORTUGUESE_HOLIDAYS: Record<string, Occasion> = {
  '4-25': 'freedom-day', '5-1': 'workers-day', '6-10': 'portugal-day', '8-15': 'assumption', '10-5': 'republic-day',
  '11-1': 'all-saints', '12-1': 'restoration-day', '12-8': 'immaculate-conception',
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

/** What the owl wears on [date] (its local day), in the south when [southern], with Portugal's holidays when [portugal]. */
export function occasionOn(date: Date, southern: boolean, portugal = false): Occasion {
  const year = date.getFullYear(), month = date.getMonth() + 1, day = date.getDate()
  if ((month === 12 && day === 31) || (month === 1 && day === 1)) return 'new-year'
  const dayNumber = (m: number, d: number) => Date.UTC(year, m - 1, d) / 86_400_000
  const easter = easterSunday(year)
  const fromEaster = dayNumber(month, day) - dayNumber(easter.month, easter.day)
  if (fromEaster >= -2 && fromEaster <= 1) return 'easter'
  if (portugal) {
    const holiday = PORTUGUESE_HOLIDAYS[`${month}-${day}`]
    if (holiday) return holiday
    if (fromEaster === 60) return 'corpus-christi'
  }
  if (month === 12) return 'christmas'
  if (month === 1 && day <= 6) return 'three-kings'
  if (fromEaster >= -50 && fromEaster <= -47) return 'carnival'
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
  return occasionOn(now, isSouthernTimeZone(zone), isPortugueseTimeZone(zone))
}

/** The owl's face dressed for [occasion]. */
export const seasonalOwlSvg = (occasion: Occasion): string => OWL_FACE_SEASONAL_SVG[occasion]

/** The reading owl, with its book, dressed for [occasion]: sign-in. */
export const seasonalReadingOwlSvg = (occasion: Occasion): string => OWL_READING_SEASONAL_SVG[occasion]
