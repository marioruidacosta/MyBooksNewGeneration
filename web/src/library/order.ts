import { searchKey } from '../text/keys'

/** How a list of books can be ordered, New books and the clubs' book list alike. */
export type BookOrder = 'title' | 'author' | 'publisher'

const ARTICLE = /^(o|a|os|as|um|uma|the|an)\s+/

/** A title to order by: case, accents, leading marks (quotes, «) and a leading article aside. */
const titleKey = (title: string): string => searchKey(title.trim()).replace(/^[^\p{L}\p{N}]+/u, '').replace(ARTICLE, '')

/** The first author by surname ("José Saramago" under S), or null without one. */
function surnameKey(authors: string[]): string | null {
  // The National Library sometimes puts several people in one entry.
  const first = authors.flatMap((a) => a.split(',')).map((a) => a.trim()).find((a) => a !== '')
  return first === undefined ? null : searchKey(`${first.slice(first.lastIndexOf(' ') + 1)} ${first}`)
}

const compare = (a: string, b: string): number => (a < b ? -1 : a > b ? 1 : 0)

/** The books in order; those without an author or publisher last, ties by title. [of] tells what a book is ordered by. */
export function inOrder<T extends { id: string }>(
  books: T[], order: BookOrder, of: (book: T) => { title: string; authors: string[]; publisher: string | null },
): T[] {
  // Keys worked out once per book, not per comparison.
  const keyed = books.map((book) => {
    const { title, authors, publisher } = of(book)
    return {
      book, title: titleKey(title),
      key: order === 'author' ? surnameKey(authors) : order === 'publisher' ? (publisher?.trim() ? searchKey(publisher) : null) : '',
    }
  })
  keyed.sort((a, b) => {
    if ((a.key === null) !== (b.key === null)) return a.key === null ? 1 : -1
    return compare(a.key ?? '', b.key ?? '') || compare(a.title, b.title) || compare(a.book.id, b.book.id)
  })
  return keyed.map((k) => k.book)
}
