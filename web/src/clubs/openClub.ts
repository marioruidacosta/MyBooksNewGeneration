import { createBook } from '../add/addBook'
import { CommunityError } from '../community/api'
import type { FeedBook } from '../community/model'
import { foundFrom } from '../community/suggestedBook'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { normalizeIsbn } from '../text/isbn'
import { libraryIndex, searchKey } from '../text/keys'
import type { ClubsApi } from './api'
import type { Club, Reading } from './model'

const SAVE_WAIT_MS = 5000

/** Waits for the library to reach the server, but never long: a slow or failed save must not keep the club closed. */
async function save(store: LibraryStore): Promise<void> {
  let timer: ReturnType<typeof setTimeout> | undefined
  const wait = new Promise<void>((done) => {
    timer = setTimeout(done, SAVE_WAIT_MS)
  })
  await Promise.race([store.refresh().catch(() => {}), wait])
  clearTimeout(timer)
}

/** What follows the colon of a title, which can be a subtitle or name a volume. */
const subtitleKey = (title: string) => searchKey(title.split(':').slice(1).join(':').trim())

/**
 * My library's copy of the club's book: the same ISBN, or the same title by the same first author. Members see the
 * progress of what is found here, so it is never another volume: of the titles that differ after the colon, only one
 * without a subtitle can still be the same book, and only when there is no doubt which.
 */
export function clubCopy(book: FeedBook, books: Book[]): Book | undefined {
  const byIsbn = book.isbn === null ? undefined : books.find((b) => b.isbn !== null && (normalizeIsbn(b.isbn) ?? b.isbn) === book.isbn)
  if (byIsbn) return byIsbn
  const copies = libraryIndex(books).copies(book.title, book.authors)
  const subtitle = subtitleKey(book.title)
  const same = copies.find((b) => subtitleKey(b.title) === subtitle)
  if (same) return same
  const possible = copies.filter((b) => subtitle === '' || subtitleKey(b.title) === '')
  return possible.length === 1 ? possible[0] : undefined
}

/** Opens a book for me, with my library's copy when there is one. False when there was nothing to do. */
async function openReading(api: ClubsApi, books: Book[], reading: Reading): Promise<boolean> {
  if (reading.copy !== null) return false
  const copy = clubCopy(reading.book, books)?.id ?? null
  if (reading.opened && copy === null) return false
  try {
    await api.openBook(reading.id, copy)
  } catch (e) {
    const kind = e instanceof CommunityError ? e.kind : null
    // Put off or finished just now, or the club itself is gone: the page tells which, asked for again.
    if (kind === 'not_available') return true
    // The server doesn't have this copy yet; it is linked the next time.
    if (copy === null || kind !== 'rejected') throw e
    if (reading.opened) return false
    return openReading(api, [], reading)
  }
  return true
}

/**
 * The club's page, with my latest progress. Looking at it is what opens its books for me, so members see my progress
 * from then on, read from my library's copies. A copy the server has linked stays: this device may be behind.
 */
export async function openClub(api: ClubsApi, store: LibraryStore, id: number): Promise<Club> {
  await save(store)
  const club = await api.page(id)
  const opened = await Promise.all(club.readings.map((r) => openReading(api, store.books(), r)))
  return opened.includes(true) ? api.page(id) : club
}

/** Makes [copy] the one the club reads my progress from. */
export async function linkCopy(api: ClubsApi, store: LibraryStore, book: Reading, copy: string): Promise<void> {
  await save(store)
  await api.openBook(book.id, copy)
}

/** Adds the club's book to my library (as To read), unless it is there by now, and links it. */
export async function addForClub(api: ClubsApi, store: LibraryStore, book: Reading): Promise<void> {
  await linkCopy(api, store, book, clubCopy(book.book, store.books())?.id ?? createBook(store, foundFrom(book.book)))
}
