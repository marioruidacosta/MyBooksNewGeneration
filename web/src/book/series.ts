import type { Book } from '../sync/model'
import { searchKey } from '../text/keys'

/** Beyond this a series number is taken for something else (a year). */
const MAX_SERIES_NUMBER = 200

/**
 * The whole numbers a series is missing, from 1 to the highest in the library, as the app's: "1", "2", "4" miss 3. "1-3"
 * fills three; "2.5" none. What comes after the highest isn't known.
 */
export function seriesGaps(numbers: (string | null)[]): number[] {
  const here = new Set<number>()
  for (const number of numbers) {
    const ends = (number ?? '').split('-').map((s) => s.trim())
    if (ends.length > 2 || ends.some((s) => !/^\d+$/.test(s) || Number(s) > MAX_SERIES_NUMBER)) continue
    for (let n = Number(ends[0]); n <= Number(ends[ends.length - 1]); n++) here.add(n)
  }
  const out: number[] = []
  for (let n = 1; n < Math.max(0, ...here); n++) if (!here.has(n)) out.push(n)
  return out
}

/** [gaps] in words: "3", "1, 2, 5", "1 to 4, 7". */
export function gapsText(gaps: number[]): string {
  const runs: [number, number][] = []
  for (const n of gaps) {
    const run = runs.at(-1)
    if (run && n === run[1] + 1) run[1] = n
    else runs.push([n, n])
  }
  return runs.map(([from, to]) => (from === to ? String(from) : to === from + 1 ? `${String(from)}, ${String(to)}` : `${String(from)} to ${String(to)}`)).join(', ')
}

/** Where a book goes in its series: by its number (the first of "1-3"), books without one last. */
const order = (number: string | null): number => {
  const n = Number.parseFloat((number ?? '').split('-')[0])
  return Number.isNaN(n) ? Infinity : n
}

/** The books of [series] in the library, in series order. */
export function seriesBooks(books: Book[], series: string): Book[] {
  const same = series.toLowerCase()
  return books
    .filter((b) => !b.deleted && b.series?.toLowerCase() === same)
    .sort((a, b) => {
      const [x, y] = [order(a.seriesNumber), order(b.seriesNumber)]
      return x === y ? searchKey(a.title).localeCompare(searchKey(b.title)) : x - y
    })
}
