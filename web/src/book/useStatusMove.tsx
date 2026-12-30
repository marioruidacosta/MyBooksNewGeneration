import { useCallback, useState, type ReactNode } from 'react'
import { keepReading } from '../readings/keep'
import type { Book, Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { FinishedDialog } from './FinishedDialog'
import { statusChange } from './status'

/**
 * Moves books to a status as the app does: the reading a Read book holds is kept when it leaves Read, and one book just
 * finished gets its "Finished!". [dialogs] goes anywhere in the page.
 */
export function useStatusMove(store: LibraryStore, onSetGoal?: () => void): {
  /** [write] saves each book's change; many books at once are finished without a dialog each. */
  move: (books: Book[], status: Status, write?: (book: Book, change: Record<string, unknown>) => void) => void
  dialogs: ReactNode
} {
  const [finished, setFinished] = useState<string | null>(null)

  const move = useCallback(
    (books: Book[], status: Status, write = (book: Book, change: Record<string, unknown>) => store.edit('books', book.id, change)) => {
      const now = Date.now()
      const moving = books.filter((b) => b.status !== status)
      for (const book of moving) {
        keepReading(store, book, status)
        write(book, statusChange(book, status, now))
      }
      if (status === 'READ' && books.length === 1 && moving.length === 1) setFinished(books[0].id)
    },
    [store],
  )

  const done = finished === null ? undefined : store.book(finished)
  return {
    move,
    dialogs: (
      <>
        {/* Undone meanwhile: nothing was finished. */}
        {done?.status === 'READ' && <FinishedDialog key={done.id} store={store} book={done} onSetGoal={onSetGoal} onClose={() => setFinished(null)} />}
      </>
    ),
  }
}
