import type { Publisher } from '../share/publisher'
import type { LibraryStore } from '../sync/store'
import type { Club } from './model'

/**
 * A synced preference per "Don't share" book whose cover photo its reader chose to show to a club: `club_cover.<book id>`
 * holds the ids of those clubs. Its public copy is taken down once none of them has the book any more. As on the phone
 * (`ClubCovers.kt`).
 */
export const CLUB_COVER_PREFIX = 'club_cover.'

const clubsOf = (store: LibraryStore, key: string) => (store.pref(key) ?? '').split(',').filter(Boolean).map(Number)

/** Notes, before the copy is made, that [club] gets the cover of my book [id]. */
export function noteCover(store: LibraryStore, id: string, club: number): void {
  const clubs = clubsOf(store, CLUB_COVER_PREFIX + id)
  if (!clubs.includes(club)) store.setPref(CLUB_COVER_PREFIX + id, [...clubs, club].join(','))
}

type Gone = (club: number, id: string) => boolean

/** By [club]'s page: it doesn't show my photo of the book. */
export const notOn = (club: Club): Gone => {
  const covers = [...club.readings, ...club.suggestions, ...club.earlier].map((b) => b.book.coverUrl)
  return (other, id) => other === club.id && !covers.some((url) => url?.endsWith(`/${id}.jpg`))
}

/** By my list of clubs: I left it, or it was closed. */
export const notIn = (clubs: { id: number }[]): Gone => (club) => !clubs.some((c) => c.id === club)

/** Forgets the clubs that are [gone] and takes down the copies that no club has; one that can't be is left for the next time. */
export async function tidyCovers(store: LibraryStore, publisher: Pick<Publisher, 'removePrivateCopy'>, gone: Gone): Promise<void> {
  for (const key of store.prefKeys(CLUB_COVER_PREFIX)) {
    const id = key.slice(CLUB_COVER_PREFIX.length)
    const before = store.pref(key)
    const clubs = clubsOf(store, key)
    const left = clubs.filter((club) => !gone(club, id))
    if (left.length === clubs.length) continue
    if (left.length === 0) {
      try {
        await publisher.removePrivateCopy(id)
      } catch {
        continue
      }
      // Shown to a club again meanwhile.
      if (store.pref(key) !== before) continue
    }
    store.setPref(key, left.length === 0 ? null : left.join(','))
  }
}
