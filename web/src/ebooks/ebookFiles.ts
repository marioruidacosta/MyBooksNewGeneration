import { useEffect } from 'react'
import type { LibraryStore } from '../sync/store'
import type { EbookShelf } from './shelf'

/** "1 KB", "1.2 MB". */
export function fileSize(bytes: number): string {
  return bytes < 1024 * 1024 ? `${String(Math.max(1, Math.round(bytes / 1024)))} KB` : `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

/** Lets go of the ebooks on this device whose book is gone (deleted here or on another device). */
export function useEbookPruning(store: LibraryStore | null, shelf: Promise<EbookShelf | null> | null): void {
  useEffect(() => {
    if (!store || !shelf) return
    let last: string | null = null
    const prune = () => {
      // Only a library the cloud has answered for: an empty or partial one may just not be here yet.
      if (!store.hasPulled || store.localCopyFailed) return
      const ids = store.books().map((b) => b.id)
      const key = ids.join('\n')
      if (key === last) return
      last = key
      void shelf.then((s) => s?.prune(new Set(ids))).catch(() => {})
    }
    prune()
    return store.subscribe(prune)
  }, [store, shelf])
}
