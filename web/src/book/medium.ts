import type { Book } from '../sync/model'

/**
 * Whether a book is an ebook rather than a paper book: as chosen or, never chosen, when it has an ebook record
 * ([ebookIds]). Its shelf has no say: an ebook's leftover place is kept, in case it is changed to Paper, and not shown.
 */
export const isEbook = (book: Book, ebookIds: ReadonlySet<string>): boolean =>
  book.medium === null ? ebookIds.has(book.id) : book.medium === 'EBOOK'
