import { eachOnce } from '../readings/readings'
import type { Book } from '../sync/model'
import { searchKey } from '../text/keys'
import { readIn } from './challenge'

/** How many names the top-author and top-publisher lists show (the app's TOP_NAMES). */
export const TOP_NAMES = 3
/** How many favourite books the review shows (the app's REVIEW_FAVOURITES). */
export const REVIEW_FAVOURITES = 3

/**
 * A year of reading in numbers, as the app's YearStats: books finished that year (Read, with a read date in it). A book
 * read twice that year counts twice, but its score, author and publisher once.
 */
export type ReadingStats = {
  year: number
  books: number
  /** Books finished in each month, January first. */
  perMonth: number[]
  /** Pages of the books that have a page count; `withoutPages` don't. */
  pages: number
  withoutPages: number
  /** Average score of the `rated` books, or null when none is rated. */
  averageScore: number | null
  rated: number
  /** First authors and publishers, most books first, ties A–Z. */
  topAuthors: [string, number][]
  topPublishers: [string, number][]
  previousYearBooks: number
}

function top(names: string[]): [string, number][] {
  const counts = new Map<string, number>()
  for (const name of names) if (name !== '') counts.set(name, (counts.get(name) ?? 0) + 1)
  return [...counts.entries()]
    .sort((a, b) => b[1] - a[1] || searchKey(a[0]).localeCompare(searchKey(b[0])))
    .slice(0, TOP_NAMES)
}

export function readingStats(books: Book[], year: number): ReadingStats {
  const read = readIn(books, year)
  const perMonth = Array.from({ length: 12 }, () => 0)
  for (const b of read) perMonth[new Date(b.dateRead ?? 0).getMonth()]++
  const once = eachOnce(read)
  const ratings = once.flatMap((b) => (b.rating === null ? [] : [b.rating]))
  return {
    year,
    books: read.length,
    perMonth,
    pages: read.reduce((sum, b) => sum + (b.pageCount ?? 0), 0),
    withoutPages: read.filter((b) => b.pageCount === null).length,
    averageScore: ratings.length === 0 ? null : ratings.reduce((a, b) => a + b, 0) / ratings.length,
    rated: ratings.length,
    topAuthors: top(once.map((b) => b.authors.split(',')[0].trim())),
    topPublishers: top(once.flatMap((b) => (b.publisher === null ? [] : [b.publisher.trim()]))),
    previousYearBooks: readIn(books, year - 1).length,
  }
}

/** The years with books read, newest first, always including [current]. */
export function statsYears(books: Book[], current: number): number[] {
  const years = books.filter((b) => b.status === 'READ' && b.dateRead !== null).map((b) => new Date(b.dateRead ?? 0).getFullYear())
  return [...new Set([...years, current])].sort((a, b) => b - a)
}

/** "vs 2025: +5", "vs 2025: −2", "Same as 2025". */
export function comparedText(stats: ReadingStats): string {
  const difference = stats.books - stats.previousYearBooks
  if (difference > 0) return `vs ${String(stats.year - 1)}: +${String(difference)}`
  if (difference < 0) return `vs ${String(stats.year - 1)}: −${String(-difference)}`
  return `Same as ${String(stats.year - 1)}`
}

/** 12345 → "12 345". */
export function groupedNumber(n: number): string {
  return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ' ')
}

/** The score shown with one decimal: 4.333 → "4.3", 4 → "4.0". */
export function scoreText(score: number): string {
  return (Math.round(score * 10) / 10).toFixed(1)
}

/** A year of reading told as a story, as the app's YearReview. */
export type YearReview = {
  stats: ReadingStats
  /** The year's challenge goal, if one was set. */
  goal: number | null
  /** The books read that year, in the order finished. */
  books: Book[]
  /** The best-scored books (at least 4 stars), highest first, then the latest read. */
  favourites: Book[]
  /** Among books with a page count; null without any, and `shortest` null when it would be `longest`. */
  longest: Book | null
  shortest: Book | null
  /** The month (1–12) with most books finished, at least 2; ties go to the earlier month. Null otherwise. */
  busiestMonth: number | null
}

export function yearReview(library: Book[], year: number, goal: number | null): YearReview {
  const stats = readingStats(library, year)
  const read = readIn(library, year).sort((a, b) => (a.dateRead ?? 0) - (b.dateRead ?? 0) || a.id.localeCompare(b.id))
  const once = eachOnce(read)
  const paged = once.filter((b) => (b.pageCount ?? 0) > 0)
  // As the app's maxWith / minWith over (pages, read date): a tie makes the later read the longest, the earlier the shortest.
  let longest: Book | null = null
  let shortest: Book | null = null
  for (const b of paged) {
    if (longest === null || (b.pageCount ?? 0) >= (longest.pageCount ?? 0)) longest = b
    if (shortest === null || (b.pageCount ?? 0) < (shortest.pageCount ?? 0)) shortest = b
  }
  let busiestMonth: number | null = null
  stats.perMonth.forEach((n, i) => {
    // A month with one book is no "busiest month" (with one book a month, every month would be).
    if (n >= 2 && (busiestMonth === null || n > stats.perMonth[busiestMonth - 1])) busiestMonth = i + 1
  })
  return {
    stats,
    goal,
    books: read,
    favourites: once
      .filter((b) => (b.rating ?? 0) >= 4)
      .sort((a, b) => (b.rating ?? 0) - (a.rating ?? 0) || (b.dateRead ?? 0) - (a.dateRead ?? 0))
      .slice(0, REVIEW_FAVOURITES),
    longest,
    shortest: shortest === longest ? null : shortest,
    busiestMonth,
  }
}
