import { takeBack } from '../readings/keep'
import { bookToFields } from '../sync/codec'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'

/**
 * Undoes a move to another status: [before] is the book as it was, [change] what the move wrote. Only the fields that
 * still hold what it wrote go back: a newer edit (here or from a phone) keeps its value, as with the merge Undo.
 */
export function undoStatus(store: LibraryStore, before: Book, change: Record<string, unknown>): void {
  const now = store.book(before.id)
  if (!now) return
  const current = bookToFields(now)
  const was = bookToFields(before)
  const back: Record<string, unknown> = {}
  for (const [f, v] of Object.entries(change)) if (current[f] === v) back[f] = was[f]
  if (Object.keys(back).length > 0) store.edit('books', before.id, back)
  const undone = store.book(before.id)
  if (before.status === 'READ' && undone) takeBack(store, undone)
}
