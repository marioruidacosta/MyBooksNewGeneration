import type { Book } from '../sync/model'
import { formatDay } from '../text/dates'

/** What is known about [b]: label and value per line, as the app's bookDetails. */
export function bookDetails(b: Book): [string, string][] {
  const rows: [string, string | null][] = [
    ['Publisher', b.publisher?.trim() ? b.publisher : null],
    ['Edition', b.edition?.trim() ? b.edition : null],
    ['Translated by', b.translator?.trim() ? b.translator : null],
    ['Published', b.publishedYear !== null ? String(b.publishedYear) : null],
    ['Pages', b.pageCount !== null ? String(b.pageCount) : null],
    ['ISBN', b.isbn],
    ['Added', b.dateAdded > 0 ? formatDay(b.dateAdded) : null],
  ]
  return rows.filter((r): r is [string, string] => r[1] !== null)
}
