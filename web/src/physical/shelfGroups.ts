import type { Book } from '../sync/model'
import { searchKey } from '../text/keys'

/** How a shelf's books are split: kept in their place on the shelf, or by author letter, year read or month added. */
export type ShelfDivider = 'none' | 'letter' | 'year' | 'month'

export type ShelfItem = { kind: 'divider'; label: string } | { kind: 'book'; book: Book }

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

/** The first author's surname, for ordering ("Miguel Sousa Tavares" is "tavares miguel sousa tavares"); '' without one. */
function surnameKey(authors: string): string {
  const first = authors.split(/[,;&]/).map((a) => a.trim()).find((a) => a !== '') ?? ''
  return first === '' ? '' : searchKey(`${first.slice(first.lastIndexOf(' ') + 1)} ${first}`)
}

type Grouped = { key: string; label: string; book: Book }

/**
 * Each book with its group and the key it sorts by: by letter, the whole surname (A to Z, then "#"); by year or month,
 * the group alone, newest first, so books keep their shelf order inside one (the sort is stable).
 */
function grouped(books: Book[], by: Exclude<ShelfDivider, 'none'>): Grouped[] {
  const rows: Grouped[] = books.map((book) => {
    if (by === 'letter') {
      const key = surnameKey(book.authors)
      // "~" sorts after every letter.
      return /^\p{L}/u.test(key) ? { key, label: key[0].toUpperCase(), book } : { key: '~', label: '#', book }
    }
    const time = by === 'year' ? book.dateRead : book.dateAdded || null
    if (time === null) return { key: '~', label: by === 'year' ? 'Not read' : 'Unknown', book }
    const d = new Date(time)
    const count = by === 'year' ? 9999 - d.getFullYear() : 999_999 - (d.getFullYear() * 12 + d.getMonth())
    const label = by === 'year' ? String(d.getFullYear()) : `${MONTHS[d.getMonth()]} ${String(d.getFullYear())}`
    return { key: String(count).padStart(6, '0'), label, book }
  })
  return rows.sort((a, b) => (a.key < b.key ? -1 : a.key > b.key ? 1 : 0))
}

/** A shelf's books ([books] in their order on the shelf) with a divider where each group starts. */
export function shelfItems(books: Book[], by: ShelfDivider): ShelfItem[] {
  if (by === 'none') return books.map((book) => ({ kind: 'book', book }))
  const items: ShelfItem[] = []
  let last: string | null = null
  for (const row of grouped(books, by)) {
    if (row.label !== last) items.push({ kind: 'divider', label: row.label })
    last = row.label
    items.push({ kind: 'book', book: row.book })
  }
  return items
}
