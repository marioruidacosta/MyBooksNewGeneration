import { BOOK_LIMITS } from '../sync/limits'

/** [notes] with [more] below them, as the app's `addToNotes`; the notes as they were when there is nothing to add. */
export function addToNotes(notes: string, more: string): string {
  const text = more.trim()
  if (text === '') return notes
  return (notes.trim() === '' ? text : `${notes}\n\n${text}`).slice(0, BOOK_LIMITS.notes)
}
