import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { bookToAskAbout, whereItStopped } from './askAbout'

const DAY = 86_400_000
const NOW = new Date(2026, 11, 27, 12).getTime()

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: `Book ${id}`, authors: 'Author', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'READING', rating: null, notes: '', dateAdded: 7, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null,
    seriesNumber: null, lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

describe('bookToAskAbout', () => {
  const ages: Record<string, number> = { a: 30, b: 20, c: 3, d: 15 }
  const at = (id: string) => NOW - ages[id] * DAY

  it('theBookLastBeingRead', () => {
    expect(bookToAskAbout([book('a'), book('b')], at, NOW)?.id).toBe('b')
  })

  it('onlyBooksBeingRead', () => {
    expect(bookToAskAbout([book('a'), book('b', { status: 'READ' })], at, NOW)?.id).toBe('a')
    expect(bookToAskAbout([book('b', { status: 'TO_READ' })], at, NOW)).toBeNull()
  })

  it('nothingWhenAnyOfThemMovedOnElsewhere', () => {
    expect(bookToAskAbout([book('a'), book('c')], at, NOW)).toBeNull()
  })

  it('aBookUpdatedExactlyFourteenDaysAgoCounts', () => {
    expect(bookToAskAbout([book('x')], () => NOW - 14 * DAY, NOW)?.id).toBe('x')
    expect(bookToAskAbout([book('x')], () => NOW - 14 * DAY + 1, NOW)).toBeNull()
  })
})

describe('whereItStopped', () => {
  const at = new Date(2026, 11, 2, 21).getTime()

  it('thePageAndTheDay', () => {
    expect(whereItStopped(book('a', { currentPage: 412, pageCount: 780, progressPercent: 52 }), at, NOW)).toBe('Page 412 of 780, last updated on 2 December.')
  })

  it('withoutAPageCount', () => {
    expect(whereItStopped(book('a', { currentPage: 412 }), at, NOW)).toBe('Page 412, last updated on 2 December.')
    expect(whereItStopped(book('a', { progressPercent: 40, pageCount: 300 }), at, NOW)).toBe('40%, last updated on 2 December.')
  })

  it('notStartedYetSaysWhenItWasBegun', () => {
    expect(whereItStopped(book('a', { dateStarted: at }), at, NOW)).toBe('No progress yet, started on 2 December.')
    expect(whereItStopped(book('a'), at, NOW)).toBe('No progress yet.')
  })

  it('anotherYearIsNamed', () => {
    expect(whereItStopped(book('a', { currentPage: 5 }), new Date(2025, 11, 2).getTime(), NOW)).toBe('Page 5, last updated on 2 December 2025.')
  })
})
