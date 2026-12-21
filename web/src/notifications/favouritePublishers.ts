import { cleanPublisher } from '../releases/releases'
import type { LibraryStore } from '../sync/store'
import { publisherMatchKey, searchKey } from '../text/keys'
import { parseNames, withName } from './favouriteNames'

/** The publishers whose new books the bell tells about: a library pref, one name per line, as the app's. */
export const FAVOURITE_PUBLISHERS = 'publishers.favourites'

export const favouritePublishers = (store: Pick<LibraryStore, 'pref'>): string[] => parseNames(store.pref(FAVOURITE_PUBLISHERS))

/** [names] with [name] (trimmed) added, unless blank or already there whatever its case, accents or punctuation. */
export const withPublisher = (names: string[], name: string): string[] => withName(names, name, publisherMatchKey)

/** Each publisher once (as first written, without the cataloguers' brackets), sorted; those not stated left out. */
export function publisherNames(names: (string | null)[]): string[] {
  const known = new Map<string, string>()
  for (const raw of names) {
    const name = cleanPublisher(raw)
    if (name !== null && !known.has(publisherMatchKey(name))) known.set(publisherMatchKey(name), name)
  }
  return [...known.values()].sort((a, b) => (searchKey(a) < searchKey(b) ? -1 : searchKey(a) > searchKey(b) ? 1 : 0))
}
