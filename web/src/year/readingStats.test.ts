import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { comparedText, groupedNumber, readingStats, statsYears, yearReview } from './readingStats'

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: '', publisher: null, publishedYear: null, pageCount: null, coverUrl: null,
    description: null, status: 'READ', rating: null, notes: '', dateAdded: 0, dateRead: null, dateStarted: null,
    currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null,
    lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const day = (y: number, m: number, d: number) => new Date(y, m - 1, d, 12).getTime()

// The same numbers as the app's ReadingStatsTest and YearReviewTest.
describe('a year in numbers, as in the app', () => {
  const books = [
    book('a', { dateRead: day(2026, 3, 1), pageCount: 300, rating: 5, authors: 'José Saramago, Tr. X', publisher: 'Porto Editora' }),
    book('b', { dateRead: day(2026, 3, 20), pageCount: 120, rating: 3, authors: 'José Saramago', publisher: 'Porto Editora' }),
    book('c', { dateRead: day(2026, 7, 9), authors: 'Eça de Queirós', publisher: 'Relógio d’Água' }),
    book('old', { dateRead: day(2025, 5, 5) }),
    book('reading', { status: 'READING', dateRead: day(2026, 4, 1) }),
  ]
  const stats = readingStats(books, 2026)

  it('countsBooksPagesAndScores', () => {
    expect(stats.books).toBe(3)
    expect(stats.pages).toBe(420)
    expect(stats.withoutPages).toBe(1)
    expect(stats.averageScore).toBe(4)
    expect(stats.rated).toBe(2)
    expect(stats.previousYearBooks).toBe(1)
    expect(stats.perMonth[2]).toBe(2)
    expect(stats.perMonth[6]).toBe(1)
  })
  it('ranksFirstAuthorsAndPublishersMostFirstThenAToZ', () => {
    expect(stats.topAuthors).toEqual([['José Saramago', 2], ['Eça de Queirós', 1]])
    expect(stats.topPublishers).toEqual([['Porto Editora', 2], ['Relógio d’Água', 1]])
  })
  it('comparesWithTheYearBefore', () => {
    expect(comparedText(stats)).toBe('vs 2025: +2')
    expect(comparedText(readingStats(books, 2025))).toBe('vs 2024: +1')
    expect(comparedText(readingStats([], 2026))).toBe('Same as 2025')
    expect(comparedText({ ...stats, books: 0, previousYearBooks: 2 })).toBe('vs 2025: −2')
  })
  it('listsYearsWithBooksNewestFirstWithThisYear', () => {
    expect(statsYears(books, 2027)).toEqual([2027, 2026, 2025])
  })
  it('groupsThousandsWithSpaces', () => {
    expect(groupedNumber(12345)).toBe('12 345')
    expect(groupedNumber(420)).toBe('420')
  })
  it('tellsTheYearAsAStory', () => {
    const review = yearReview(books, 2026, 10)
    expect(review.goal).toBe(10)
    expect(review.books.map((b) => b.id)).toEqual(['a', 'b', 'c'])
    expect(review.favourites.map((b) => b.id)).toEqual(['a'])
    expect(review.longest?.id).toBe('a')
    expect(review.shortest?.id).toBe('b')
    expect(review.busiestMonth).toBe(3)
  })
  it('hasNoBusiestMonthWithOneBookAMonthAndNoShortestWithOnePagedBook', () => {
    const review = yearReview([book('x', { dateRead: day(2026, 1, 1), pageCount: 10 }), book('y', { dateRead: day(2026, 2, 1) })], 2026, null)
    expect(review.busiestMonth).toBeNull()
    expect(review.longest?.id).toBe('x')
    expect(review.shortest).toBeNull()
  })
})
