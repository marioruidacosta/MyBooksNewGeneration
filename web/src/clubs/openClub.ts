import { addBook } from '../add/addBook'
import { CommunityError } from '../community/api'
import { foundFrom } from '../community/suggestedBook'
import type { LibraryStore } from '../sync/store'
import { findInLibrary } from '../text/keys'
import type { ClubsApi } from './api'
import type { Club, CurrentBook } from './model'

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

/**
 * The club's page, with my latest progress. Looking at it is what opens the current book for me, so members see my
 * progress from then on, read from my library's copy. A copy the server has linked stays: this device may be behind.
 */
export async function openClub(api: ClubsApi, store: LibraryStore, id: number): Promise<Club> {
  await save(store)
  const club = await api.page(id)
  const { current } = club
  if (current === null || current.copy !== null) return club
  const copy = findInLibrary(current.book, store.books())?.id ?? null
  if (current.opened && copy === null) return club
  try {
    await api.openBook(current.id, copy)
  } catch (e) {
    // The server doesn't have this copy yet; it is linked the next time.
    if (copy === null || !(e instanceof CommunityError) || e.kind !== 'rejected') throw e
    if (current.opened) return club
    await api.openBook(current.id, null)
  }
  return api.page(id)
}

/** Makes [copy] the one the club reads my progress from. */
export async function linkCopy(api: ClubsApi, store: LibraryStore, book: CurrentBook, copy: string): Promise<void> {
  await save(store)
  await api.openBook(book.id, copy)
}

/** Adds the club's book to my library (as To read) and links it. */
export async function addForClub(api: ClubsApi, store: LibraryStore, book: CurrentBook): Promise<void> {
  await linkCopy(api, store, book, addBook(store, foundFrom(book.book)).id)
}
