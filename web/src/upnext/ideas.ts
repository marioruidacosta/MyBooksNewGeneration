import type { Book } from '../sync/model'
import { authorKey, firstAuthor, firstAuthorKey, searchKey } from '../text/keys'

/** A book of To read worth picking next, and why. */
export type ShelfIdea = { book: Book; reason: string }

const MAX_IDEAS = 3

/** A book that came in the last three months isn't waiting yet. */
const WAITING_AFTER = 90 * 86_400_000

/** Beyond this a series number is taken for something else (a year). */
const MAX_SERIES_NUMBER = 200

const monthFormat = new Intl.DateTimeFormat('en-GB', { month: 'long', year: 'numeric' })

/** Where a book stands in its series, "1-3" from 1 to 3; null without a number. */
function numbers(book: Book): { first: number; last: number } | null {
  if (book.series === null || book.seriesNumber === null) return null
  const ends = book.seriesNumber.split('-').map((s) => (/^\s*\d+(\.\d+)?\s*$/.test(s) ? Number(s) : NaN))
  if (ends.length > 2 || ends.some((n) => Number.isNaN(n) || n > MAX_SERIES_NUMBER)) return null
  return { first: ends[0], last: ends[ends.length - 1] }
}

const seriesKey = (book: Book) => searchKey(book.series ?? '')

/**
 * Up to three books from To read, each with its reason: the next of a series, one by an author given five stars, the one
 * waiting longest. One of each kind before a second of any, and one book of each author. Those [chosen] for Up next and
 * those lent out stay out, and so does a series' later book while the ones before it are unread.
 */
export function ideasFromShelves(books: Book[], chosen: string[], now: number): ShelfIdea[] {
  const here = books.filter((b) => !b.deleted)

  // How far each series has been read, and when it was last touched.
  const reached = new Map<string, { number: number; at: number }>()
  for (const b of here) {
    const n = numbers(b)
    if (n === null || (b.status !== 'READ' && b.status !== 'READING')) continue
    const was = reached.get(seriesKey(b)) ?? { number: 0, at: 0 }
    reached.set(seriesKey(b), { number: Math.max(was.number, n.last), at: Math.max(was.at, b.dateRead ?? b.dateStarted ?? 0) })
  }
  const tooEarly = (b: Book) => {
    const n = numbers(b)
    return n !== null && n.first > Math.floor(reached.get(seriesKey(b))?.number ?? 0) + 1
  }
  const waiting = here
    .filter((b) => b.status === 'TO_READ' && b.lentTo === null && !chosen.includes(b.id) && !tooEarly(b))
    .sort((a, b) => a.dateAdded - b.dateAdded || searchKey(a.title).localeCompare(searchKey(b.title)))

  const next: ShelfIdea[] = [...reached.entries()]
    .sort(([a, x], [b, y]) => y.at - x.at || a.localeCompare(b))
    .flatMap(([series, { number }]) => {
      const after = waiting
        .flatMap((book) => {
          const n = numbers(book)
          return n !== null && seriesKey(book) === series && n.first > number ? [{ book, first: n.first }] : []
        })
        .sort((a, b) => a.first - b.first)
      return after.slice(0, 1).map(({ book }) => ({ book, reason: `Next in ${book.series ?? ''}` }))
    })

  const loved = [...new Set(
    here.filter((b) => b.rating === 5).sort((a, b) => (b.dateRead ?? 0) - (a.dateRead ?? 0)).map((b) => firstAuthorKey(b.authors)),
  )].filter((key) => key !== '')
  const byLoved: ShelfIdea[] = loved.flatMap((key) =>
    waiting.filter((b) => firstAuthorKey(b.authors) === key).slice(0, 1)
      .map((book) => ({ book, reason: `You gave ${firstAuthor(book.authors)} 5 stars` })))

  const longest: ShelfIdea[] = waiting
    .filter((b) => now - b.dateAdded >= WAITING_AFTER)
    .map((book) => ({ book, reason: `Waiting since ${monthFormat.format(new Date(book.dateAdded))}` }))

  const out: ShelfIdea[] = []
  const taken = (idea: ShelfIdea) => {
    const author = authorKey(firstAuthor(idea.book.authors))
    return out.some((o) => o.book.id === idea.book.id || (author !== '' && firstAuthorKey(o.book.authors) === author))
  }
  const kinds = [next, byLoved, longest]
  while (out.length < MAX_IDEAS && kinds.some((k) => k.length > 0)) {
    for (const kind of kinds) {
      while (kind.length > 0 && taken(kind[0])) kind.shift()
      const idea = kind.shift()
      if (idea && out.length < MAX_IDEAS) out.push(idea)
    }
  }
  return out
}
