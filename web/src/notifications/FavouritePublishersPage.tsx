import { useEffect, useMemo, useState, useSyncExternalStore } from 'react'
import { releasesClient, type ReleasesClient } from '../releases/releasesClient'
import type { LibraryStore } from '../sync/store'
import { publisherMatchKey } from '../text/keys'
import { FAVOURITE_PUBLISHERS, publisherNames } from './favouritePublishers'
import { FavouriteNamesPage, type FavouriteWords } from './FavouriteNamesPage'
import { latestFinished } from './noticeCenter'

const WORDS: FavouriteWords = {
  title: 'Favourite publishers',
  intro: "The bell tells you when New in Portugal has new books from one of them that aren't in your library.",
  field: 'Publisher',
  none: 'No favourite publishers yet. Type a name above.',
}

/** The publishers whose new books the bell tells about; the library's and New in Portugal's are offered while typing. */
export function FavouritePublishersPage({ store, client = releasesClient() }: { store: LibraryStore; client?: ReleasesClient }) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const [listed, setListed] = useState<(string | null)[]>([])
  useEffect(() => {
    let live = true
    latestFinished(client).then(
      (found) => live && setListed((found?.books ?? []).map((b) => b.publisher)),
      () => {},   // Without the lists, the library's own.
    )
    return () => {
      live = false
    }
  }, [client])
  const known = useMemo(() => publisherNames([...books.filter((b) => !b.deleted).map((b) => b.publisher), ...listed]), [books, listed])
  return <FavouriteNamesPage store={store} pref={FAVOURITE_PUBLISHERS} sameName={publisherMatchKey} known={known} words={WORDS} />
}
