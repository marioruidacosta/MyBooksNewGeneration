import type { LibraryStore } from '../sync/store'
import { authorKey, searchKey } from '../text/keys'

/** The authors whose new books the bell tells about: a library pref, one name per line, as the app's. */
export const FAVOURITE_AUTHORS = 'authors.favourites'

export const parseFavourites = (value: string | null | undefined): string[] =>
  (value ?? '').split('\n').map((s) => s.trim()).filter((s) => s !== '')

export const favouriteAuthors = (store: Pick<LibraryStore, 'pref'>): string[] => parseFavourites(store.pref(FAVOURITE_AUTHORS))

/** [names] with [name] (trimmed) added, unless blank or already there whatever its order or accents. */
export function withAuthor(names: string[], name: string): string[] {
  const clean = name.trim()
  return clean === '' || names.some((n) => authorKey(n) === authorKey(clean)) ? names : [...names, clean]
}

/** The library's authors, each once (as first written), sorted. */
export function authorNames(authorsFields: string[]): string[] {
  const known = new Map<string, string>()
  for (const field of authorsFields) {
    for (const name of field.split(',').map((s) => s.trim()).filter((s) => s !== '')) if (!known.has(authorKey(name))) known.set(authorKey(name), name)
  }
  return [...known.values()].sort((a, b) => (searchKey(a) < searchKey(b) ? -1 : searchKey(a) > searchKey(b) ? 1 : 0))
}
