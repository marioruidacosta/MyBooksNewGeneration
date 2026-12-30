import type { Book } from '../sync/model'

/**
 * One time a book was read (ms); null: the day isn't known. The book itself holds its latest reading (or the one going
 * on); the ones before it are a library pref of their own per book, as the app's.
 */
export type Reading = { started: number | null; finished: number | null }

export const READINGS_PREFIX = 'readings.'

const DAY = 86_400_000
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

const time = (v: unknown): number | null => (Number.isInteger(v) ? (v as number) : null)

/** The readings stored as [value] (as in the app); none when there is no value or it can't be read. */
export function parseReadings(value: string | null): Reading[] {
  let raw: unknown
  try {
    raw = JSON.parse(value ?? '')
  } catch {
    return []
  }
  if (!Array.isArray(raw) || raw.some((r) => typeof r !== 'object' || r === null)) return []
  return (raw as Record<string, unknown>[]).map((r) => ({ started: time(r.started), finished: time(r.finished) }))
}

/** As stored and synced; null for none. */
export const storedReadings = (readings: Reading[]): string | null =>
  readings.length === 0 ? null : JSON.stringify(readings.map(({ started, finished }) => ({ started, finished })))

export const sameReading = (a: Reading, b: Reading): boolean => a.started === b.started && a.finished === b.finished

/** Finished last first; the ones whose last day isn't known at the end. */
export function latestFirst(readings: Reading[]): Reading[] {
  const at = (v: number | null) => v ?? -Number.MAX_VALUE
  return readings.slice().sort((a, b) => at(b.finished) - at(a.finished) || at(b.started) - at(a.started))
}

/** "Read once", "Read twice", "Read 3 times". */
export const readTimes = (times: number): string => (times === 1 ? 'Read once' : times === 2 ? 'Read twice' : `Read ${String(times)} times`)

/** "Reading for the 3rd time". */
export function readingForThe(time: number): string {
  const teen = time % 100 >= 11 && time % 100 <= 13
  return `Reading for the ${String(time)}${(teen ? undefined : ['st', 'nd', 'rd'][(time % 10) - 1]) ?? 'th'} time`
}

/** The months they were finished in, first to last: "March 2024, December 2026"; null when no day is known. */
export function monthsRead(readings: Reading[]): string | null {
  const days = readings.flatMap((r) => r.finished ?? []).sort((a, b) => a - b).map((ms) => new Date(ms))
  return [...new Set(days.map((d) => `${MONTHS[d.getMonth()]} ${String(d.getFullYear())}`))].join(', ') || null
}

/** The day of [ms] on the reader's calendar, as a number of days. */
const dayNumber = (ms: number) => {
  const d = new Date(ms)
  return Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / DAY
}

/** How many days went by from the first to the last (1 for the same day); null when one of them isn't known. */
export const readingDays = ({ started, finished }: Reading): number | null =>
  started === null || finished === null ? null : Math.max(1, dayNumber(finished) - dayNumber(started))

/** What's wrong with the days of a reading, or null when they can be saved. */
export const readingProblem = ({ started, finished }: Reading): string | null =>
  started !== null && finished !== null && dayNumber(finished) < dayNumber(started) ? "It can't be finished before it was started" : null

/**
 * These books, and for each earlier reading whose last day is known a Read copy of its book with that reading's days:
 * what the challenges and the year's numbers count, so every reading counts in its own year.
 */
export const withReadings = (books: Book[], earlier: (id: string) => Reading[]): Book[] =>
  books.flatMap((book) => [
    book,
    ...earlier(book.id).filter((r) => r.finished !== null).map((r): Book => ({
      ...book, status: 'READ', dateRead: r.finished, dateStarted: r.started, currentPage: book.pageCount, progressPercent: 100,
    })),
  ])

/** Each book once, however often it is here (see [withReadings]): for what belongs to the book, as its score. */
export function eachOnce(books: Book[]): Book[] {
  const seen = new Set<string>()
  return books.filter((b) => !seen.has(b.id) && seen.add(b.id))
}
