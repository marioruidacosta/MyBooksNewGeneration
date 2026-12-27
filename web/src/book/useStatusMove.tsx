import { useCallback, useState, type ReactNode } from 'react'
import { ConfirmDialog } from '../community/ui'
import type { Book, Status } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { formatDay } from '../text/dates'
import { FinishedDialog } from './FinishedDialog'
import { statusChange } from './status'

type Asking = { title: string; body: string; go: () => void }

/** What reading [again] (Read books) erases, in the question's words. */
function question(again: Book[]): Omit<Asking, 'go'> {
  const dated = again.filter((b) => b.dateRead !== null)
  const restart = 'Its progress starts again at 0%.'
  if (again.length === 1) {
    const [{ title, dateRead }] = again
    return { title: `Read ${title} again?`, body: dateRead === null ? restart : `Its finish date, ${formatDay(dateRead)}, will be erased.` }
  }
  return {
    title: `Read ${String(again.length)} books again?`,
    body: dated.length === 0 ? 'Their progress starts again at 0%.' : 'Their finish dates will be erased.',
  }
}

/**
 * Moves books to a status as the app does: a Read book back to Reading asks first (its finish date goes), and one book
 * just finished gets its "Finished!". [dialogs] goes anywhere in the page.
 */
export function useStatusMove(store: LibraryStore, onSetGoal?: () => void): {
  /** [write] saves each book's change; many books at once are finished without a dialog each. */
  move: (books: Book[], status: Status, write?: (book: Book, change: Record<string, unknown>) => void) => void
  dialogs: ReactNode
} {
  const [asking, setAsking] = useState<Asking | null>(null)
  const [finished, setFinished] = useState<string | null>(null)

  const move = useCallback(
    (books: Book[], status: Status, write = (book: Book, change: Record<string, unknown>) => store.edit('books', book.id, change)) => {
      const ids = books.filter((b) => b.status !== status).map((b) => b.id)
      const go = () => {
        const now = Date.now()
        for (const id of ids) {
          // As it is now: it may have changed while the question was open.
          const book = store.book(id)
          if (book && book.status !== status) write(book, statusChange(book, status, now))
        }
        if (status === 'READ' && books.length === 1 && ids.length === 1) setFinished(ids[0])
      }
      const again = status === 'READING' ? books.filter((b) => b.status === 'READ') : []
      if (again.length > 0) setAsking({ ...question(again), go })
      else go()
    },
    [store],
  )

  const done = finished === null ? undefined : store.book(finished)
  return {
    move,
    dialogs: (
      <>
        {asking && (
          <ConfirmDialog
            title={asking.title}
            body={asking.body}
            confirm="Read again"
            onConfirm={async () => asking.go()}
            onClose={() => setAsking(null)}
          />
        )}
        {/* Undone meanwhile: nothing was finished. */}
        {done?.status === 'READ' && <FinishedDialog key={done.id} store={store} book={done} onSetGoal={onSetGoal} onClose={() => setFinished(null)} />}
      </>
    ),
  }
}
