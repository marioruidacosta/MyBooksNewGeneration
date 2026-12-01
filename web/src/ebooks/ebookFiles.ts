import { useEffect, useState } from 'react'
import type { Medium } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import type { EbookInfo, EbookShelf } from './shelf'

/** "1 KB", "1.2 MB". */
export function fileSize(bytes: number): string {
  return bytes < 1024 * 1024 ? `${String(Math.max(1, Math.round(bytes / 1024)))} KB` : `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

/**
 * The ebook of a book kept on this device (null: none, or not known yet), and what tells of a change to it. It is read
 * again when the book's [medium] changes: the file of one made a paper book on another device goes.
 */
export function useEbookHere(shelf: Promise<EbookShelf | null>, bookId: string, medium: Medium | null = null): [EbookInfo | null, (here: EbookInfo | null) => void] {
  const [here, setHere] = useState<EbookInfo | null>(null)
  useEffect(() => {
    let live = true
    void shelf
      .then((s) => s?.info(bookId))
      .then((info) => live && setHere(info ?? null))
      .catch(() => {})
    return () => {
      live = false
    }
  }, [shelf, bookId, medium])
  return [here, setHere]
}

/**
 * Keeps this device's ebooks in step with the library: lets go of the ones whose book is gone (deleted here or on another
 * device) or was made a paper book, and marks a book never chosen as an ebook when its file is here (so every device
 * knows).
 */
export function useEbookPruning(store: LibraryStore | null, shelf: Promise<EbookShelf | null> | null): void {
  useEffect(() => {
    if (!store || !shelf) return
    let last: string | null = null
    let listed: unknown = null
    const tidy = async (s: EbookShelf) => {
      await s.prune((id) => {
        const book = store.book(id)
        return book !== undefined && book.medium !== 'PAPER'
      })
      for (const id of await s.ids()) if (store.book(id)?.medium === null) store.edit('books', id, { medium: 'EBOOK' })
    }
    const prune = () => {
      // Only a library the cloud has answered for: an empty or partial one may just not be here yet.
      if (!store.hasPulled || store.localCopyFailed) return
      // The same list (the store keeps it until its data changes): sync status and the like, nothing to read through.
      const books = store.books()
      if (books === listed) return
      listed = books
      const key = books.map((b) => `${b.id} ${b.medium ?? ''}`).join('\n')
      if (key === last) return
      last = key
      void shelf.then((s) => s && tidy(s)).catch(() => {})
    }
    prune()
    return store.subscribe(prune)
  }, [store, shelf])
}
