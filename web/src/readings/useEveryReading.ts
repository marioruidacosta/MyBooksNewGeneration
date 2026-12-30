import { useMemo, useSyncExternalStore } from 'react'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { everyReading } from './keep'
import { READINGS_PREFIX } from './readings'

/** [everyReading], kept up to date: what the challenges and the year's numbers count. */
export function useEveryReading(store: LibraryStore): Book[] {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const kept = useSyncExternalStore(store.subscribe, () => store.prefKeys(READINGS_PREFIX).map((key) => `${key}${store.pref(key) ?? ''}`).join('\n'))
  return useMemo(() => (kept === '' ? books : everyReading(store)), [store, books, kept])
}
