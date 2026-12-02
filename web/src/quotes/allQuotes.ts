import type { Book, Quote } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { searchKey } from '../text/keys'

/** A quote with the book it is from. */
export type QuoteItem = { quote: Quote; book: Book }

/** Every quote of the library with its book, newest first. */
export function quoteItems(store: LibraryStore, quotes: Quote[] = store.allQuotes()): QuoteItem[] {
  const out: QuoteItem[] = []
  for (const quote of quotes) {
    const book = store.book(quote.bookId)
    if (book) out.push({ quote, book })
  }
  return out
}

/** The quotes holding every word of [query] in their text, title or authors, case and accents aside; all for a blank one. */
export function matchQuotes(items: QuoteItem[], query: string): QuoteItem[] {
  const words = searchKey(query).split(/\s+/).filter((w) => w !== '')
  if (words.length === 0) return items
  return items.filter(({ quote, book }) => {
    const hay = searchKey(`${quote.text} ${book.title} ${book.authors}`)
    return words.every((w) => hay.includes(w))
  })
}
