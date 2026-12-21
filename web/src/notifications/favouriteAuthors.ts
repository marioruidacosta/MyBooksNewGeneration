import type { LibraryStore } from '../sync/store'
import { authorKey, searchKey } from '../text/keys'
import { parseNames, withName } from './favouriteNames'

/** The authors whose new books the bell tells about: a library pref, one name per line, as the app's. */
export const FAVOURITE_AUTHORS = 'authors.favourites'

export const favouriteAuthors = (store: Pick<LibraryStore, 'pref'>): string[] => parseNames(store.pref(FAVOURITE_AUTHORS))

/** [names] with [name] (trimmed) added, unless blank or already there whatever its order or accents. */
export const withAuthor = (names: string[], name: string): string[] => withName(names, name, authorKey)

/** The library's authors, each once (as first written), sorted. */
export function authorNames(authorsFields: string[]): string[] {
  const known = new Map<string, string>()
  for (const field of authorsFields) {
    for (const name of field.split(',').map((s) => s.trim()).filter((s) => s !== '')) if (!known.has(authorKey(name))) known.set(authorKey(name), name)
  }
  return [...known.values()].sort((a, b) => (searchKey(a) < searchKey(b) ? -1 : searchKey(a) > searchKey(b) ? 1 : 0))
}
