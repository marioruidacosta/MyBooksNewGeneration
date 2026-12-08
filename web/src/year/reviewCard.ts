import type { Book } from '../sync/model'
import type { YearReview } from './readingStats'

/** How many covers the card's mosaic shows (the app's MOSAIC). */
export const MOSAIC = 24

/** A book as the card shows it. [bookId] only on one's own card (its books open, its photo covers show). */
export type CardBook = { title: string; cover: string | null; rating: number | null; pages: number | null; bookId: string | null }

/**
 * Everything a year-in-review card shows, the same JSON in the app: one's own card is drawn from it, and a published
 * review carries it (without photo covers or book ids) so friends see the same card.
 */
export type ReviewCardData = {
  v: 1
  year: number
  books: number
  pages: number
  average: number | null
  goal: number | null
  favourites: CardBook[]
  longest: CardBook | null
  shortest: CardBook | null
  busiestMonth: { month: number; books: number } | null
  topAuthor: { name: string; books: number } | null
  first: string | null
  latest: string | null
  mosaic: CardBook[]
}

const cardBook = (b: Book): CardBook => ({ title: b.title, cover: b.coverUrl, rating: b.rating, pages: b.pageCount, bookId: b.id })

export function cardData(r: YearReview): ReviewCardData {
  const top = r.stats.topAuthors[0]
  return {
    v: 1,
    year: r.stats.year,
    books: r.stats.books,
    pages: r.stats.pages,
    average: r.stats.averageScore,
    goal: r.goal,
    favourites: r.favourites.map(cardBook),
    longest: r.longest && cardBook(r.longest),
    shortest: r.shortest && cardBook(r.shortest),
    busiestMonth: r.busiestMonth === null ? null : { month: r.busiestMonth, books: r.stats.perMonth[r.busiestMonth - 1] },
    topAuthor: top && top[1] > 1 ? { name: top[0], books: top[1] } : null,
    first: r.books[0]?.title ?? null,
    latest: r.books.length > 1 ? r.books[r.books.length - 1].title : null,
    mosaic: r.books.slice(-MOSAIC).map(cardBook),
  }
}

/** Only covers anyone may load (https links); one's own photos are private, so friends see a title tile there. */
const shared = (b: CardBook): CardBook => ({ ...b, cover: b.cover?.startsWith('https://') ? b.cover : null, bookId: null })

export function forFriends(c: ReviewCardData): ReviewCardData {
  return {
    ...c,
    favourites: c.favourites.map(shared),
    longest: c.longest && shared(c.longest),
    shortest: c.shortest && shared(c.shortest),
    mosaic: c.mosaic.map(shared),
  }
}

const isNum = (x: unknown): x is number => typeof x === 'number' && Number.isFinite(x)
const numOrNull = (x: unknown) => x === null || isNum(x)
const strOrNull = (x: unknown) => x === null || typeof x === 'string'
const isBook = (x: unknown): x is CardBook => {
  if (typeof x !== 'object' || x === null) return false
  const b = x as Record<string, unknown>
  return typeof b.title === 'string' && strOrNull(b.cover) && numOrNull(b.rating) && numOrNull(b.pages) && strOrNull(b.bookId)
}

/** A published card as sent by the server; null when it isn't one this version can draw. */
export function parseCardData(x: unknown): ReviewCardData | null {
  if (typeof x !== 'object' || x === null) return null
  const c = x as Record<string, unknown>
  const pair = (p: unknown, k: string, n: string) =>
    p === null || (typeof p === 'object' && isNum((p as Record<string, unknown>)[n]) && (p as Record<string, unknown>)[k] !== undefined)
  const ok =
    c.v === 1 && isNum(c.year) && isNum(c.books) && isNum(c.pages) && numOrNull(c.average) && numOrNull(c.goal) &&
    Array.isArray(c.favourites) && c.favourites.every(isBook) && (c.longest === null || isBook(c.longest)) &&
    (c.shortest === null || isBook(c.shortest)) && pair(c.busiestMonth, 'month', 'books') && pair(c.topAuthor, 'name', 'books') &&
    strOrNull(c.first) && strOrNull(c.latest) && Array.isArray(c.mosaic) && c.mosaic.every(isBook)
  return ok ? (c as ReviewCardData) : null
}
