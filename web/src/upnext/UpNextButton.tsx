import { useSyncExternalStore } from 'react'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { addToUpNext, removeFromUpNext, UP_NEXT, UP_NEXT_FULL, upNextBooks } from './list'

/** On the page of a book in To read: puts it in Up next, or takes it out. */
export function UpNextButton({ store, book }: { store: LibraryStore; book: Book }) {
  const toast = useToast()
  useSyncExternalStore(store.subscribe, () => store.pref(UP_NEXT))
  if (book.status !== 'TO_READ') return null
  const chosen = upNextBooks(store).some((b) => b.id === book.id)
  return (
    <div className="glance__suggest">
      <button
        type="button"
        onClick={() => {
          if (chosen) removeFromUpNext(store, book.id)
          else if (!addToUpNext(store, book.id)) toast.show(UP_NEXT_FULL)
        }}
      >
        {chosen ? 'Remove from Up next' : 'Add to Up next'}
      </button>
    </div>
  )
}
