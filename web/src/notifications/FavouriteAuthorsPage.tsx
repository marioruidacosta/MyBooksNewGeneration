import { useMemo, useSyncExternalStore } from 'react'
import type { LibraryStore } from '../sync/store'
import { authorKey } from '../text/keys'
import { authorNames, FAVOURITE_AUTHORS } from './favouriteAuthors'
import { FavouriteNamesPage, type FavouriteWords } from './FavouriteNamesPage'

const WORDS: FavouriteWords = {
  title: 'Favourite authors',
  intro: "The bell tells you when New in Portugal has a new book by one of them that isn't in your library.",
  field: 'Author',
  none: 'No favourite authors yet. Type a name above.',
}

/** The authors whose new books the bell tells about; the library's are offered while typing. */
export function FavouriteAuthorsPage({ store }: { store: LibraryStore }) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const known = useMemo(() => authorNames(books.filter((b) => !b.deleted).map((b) => b.authors)), [books])
  return <FavouriteNamesPage store={store} pref={FAVOURITE_AUTHORS} sameName={authorKey} known={known} words={WORDS} />
}
