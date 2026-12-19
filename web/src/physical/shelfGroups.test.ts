import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { shelfItems, type ShelfItem } from './shelfGroups'

const book = (id: string, authors: string, extra: Partial<Book> = {}): Book => ({
  id, isbn: null, title: id, authors, publisher: null, publishedYear: null, pageCount: null, coverUrl: null, description: null,
  status: 'READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null, currentPage: null, progressPercent: null,
  review: '', tags: [], series: null, seriesNumber: null, lentTo: null, lentOn: null, shelfId: 's', shelfPosition: null, edition: null,
  translator: null, medium: null, deleted: false, ...extra,
})

/** Dividers as "[X]", books by id. */
const show = (items: ShelfItem[]): string[] => items.map((i) => (i.kind === 'divider' ? `[${i.label}]` : i.book.id))

const at = (y: number, m: number, d = 10): number => new Date(y, m - 1, d).getTime()

describe('shelfItems', () => {
  it('keepsTheShelfOrderWithoutDividers', () => {
    const books = [book('b', 'Eça de Queirós'), book('a', 'José Saramago')]
    expect(show(shelfItems(books, 'none'))).toEqual(['b', 'a'])
  })

  it('byLetterSortsByTheFirstAuthorsSurnameWithAccentsAside', () => {
    const books = [
      book('saramago', 'José Saramago'),
      book('tavares', 'Miguel Sousa Tavares'),
      book('queiros', 'Eça de Queirós'),
      book('anon', ''),
      book('both', 'Ágata Silva, Rui Zink'),
    ]
    expect(show(shelfItems(books, 'letter'))).toEqual(['[Q]', 'queiros', '[S]', 'saramago', 'both', '[T]', 'tavares', '[#]', 'anon'])
  })

  it('byYearPutsTheNewestYearReadFirstAndUnreadLast', () => {
    const books = [
      book('old', 'A', { dateRead: at(2019, 5) }),
      book('none', 'B'),
      book('new', 'C', { dateRead: at(2026, 2) }),
      book('new2', 'D', { dateRead: at(2026, 11) }),
    ]
    expect(show(shelfItems(books, 'year'))).toEqual(['[2026]', 'new', 'new2', '[2019]', 'old', '[Not read]', 'none'])
  })

  it('byMonthPutsTheNewestMonthAddedFirst', () => {
    const books = [
      book('nov', 'A', { dateAdded: at(2026, 11) }),
      book('dec', 'B', { dateAdded: at(2026, 12, 3) }),
      book('dec2', 'C', { dateAdded: at(2026, 12, 20) }),
    ]
    expect(show(shelfItems(books, 'month'))).toEqual(['[December 2026]', 'dec', 'dec2', '[November 2026]', 'nov'])
  })
})
