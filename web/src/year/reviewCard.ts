import type { Book } from '../sync/model'
import { REVIEW_FAVOURITES, type YearReview } from './readingStats'

/** How many covers the card's mosaic shows (the app's MOSAIC). */
export const MOSAIC = 24

/** How many of the mosaic's covers the shared picture shows (the last ones read, two rows), as the app's PICTURE_MOSAIC. */
export const PICTURE_MOSAIC = 14

/** A fact of the card the shared picture can show. */
export type ReviewFact = 'longest' | 'busiestMonth' | 'topAuthor' | 'shortest' | 'first'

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

/** Every card book through [f]. */
const mapBooks = (c: ReviewCardData, f: (b: CardBook) => CardBook): ReviewCardData => ({
  ...c,
  favourites: c.favourites.map(f),
  longest: c.longest && f(c.longest),
  shortest: c.shortest && f(c.shortest),
  mosaic: c.mosaic.map(f),
})

/**
 * Only covers anyone may load: https links, and the public copies of shared books' photos ([photoCopy], by book id, as
 * "shared-covers/…" paths). Other photos are private, so friends see a title tile there.
 */
export function forFriends(c: ReviewCardData, photoCopy: (bookId: string) => string | null = () => null): ReviewCardData {
  return mapBooks(c, (b) => ({
    ...b,
    cover: b.cover?.startsWith('https://') ? b.cover : b.bookId === null ? null : photoCopy(b.bookId),
    bookId: null,
  }))
}

/** Every cover through [link]: a received card's "shared-covers/…" paths become links to the server's copies. */
export const withCoverLinks = (c: ReviewCardData, link: (url: string | null) => string | null): ReviewCardData =>
  mapBooks(c, (b) => ({ ...b, cover: link(b.cover) }))

/** The two facts the shared picture shows: Longest and Busiest month, else the next ones this card has. */
export function pictureFacts(c: ReviewCardData): ReviewFact[] {
  const has: [ReviewFact, unknown][] = [
    ['longest', c.longest], ['busiestMonth', c.busiestMonth], ['topAuthor', c.topAuthor], ['shortest', c.shortest], ['first', c.first],
  ]
  return has.filter(([, value]) => value !== null).map(([fact]) => fact).slice(0, 2)
}

/**
 * The only covers a received card may load: the book catalogues' and the shared copies on this server, as the server's
 * allowed_cover_url() has it. Any other address would tell its owner who looks at the card.
 */
const CARD_COVER =
  /^(https:\/\/(books\.google\.com|books\.googleusercontent\.com|covers\.openlibrary\.org|rnod\.bnportugal\.gov\.pt)(\/|$)|shared-covers\/[\w-]+\/[\w-]+\.jpg$)/

const within = (n: number | null, low: number, high: number) => (n !== null && Number.isInteger(n) && n >= low && n <= high ? n : null)

/** What a card can show of [c], which someone else wrote: values no card holds become null, extra books are left out. */
function drawable(c: ReviewCardData): ReviewCardData {
  const month = within(c.busiestMonth?.month ?? null, 1, 12)
  return mapBooks(
    {
      ...c,
      goal: within(c.goal, 1, Number.MAX_SAFE_INTEGER),
      busiestMonth: c.busiestMonth && month !== null ? c.busiestMonth : null,
      favourites: c.favourites.slice(0, REVIEW_FAVOURITES),
      mosaic: c.mosaic.slice(0, MOSAIC),
    },
    (b) => ({ ...b, cover: b.cover !== null && CARD_COVER.test(b.cover) ? b.cover : null, rating: within(b.rating, 1, 5) }),
  )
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
  return ok ? drawable(c as ReviewCardData) : null
}
