import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { readIn, readWithoutDate } from '../year/challenge'
import { cardData } from '../year/reviewCard'
import { yearReview } from '../year/readingStats'
import {
  eachOnce, latestFirst, monthsRead, parseReadings, readingDays, readingForThe, readingProblem, readTimes, storedReadings, withReadings,
  type Reading,
} from './readings'

const day = (y: number, m: number, d: number) => new Date(y, m - 1, d).getTime()
const reading = (started: number | null, finished: number | null): Reading => ({ started, finished })
const first = reading(null, day(2024, 3, 12))
const second = reading(day(2026, 12, 5), day(2026, 12, 27))
const book = (id: string, over: Partial<Book> = {}) => ({
  id, title: id, authors: '', publisher: null, status: 'TO_READ', dateRead: null, dateStarted: null, rating: null, pageCount: null,
  currentPage: null, progressPercent: null, coverUrl: null, ...over,
}) as Book

// The same cases as the app's ReadingsTest.
describe('readings', () => {
  it('areStoredAsTheAppStoresThem', () => {
    const text = '[{"started":5,"finished":9},{"started":null,"finished":3}]'
    expect(storedReadings([reading(5, 9), reading(null, 3)])).toBe(text)
    expect(parseReadings(text)).toEqual([reading(5, 9), reading(null, 3)])
    expect(storedReadings([])).toBeNull()
    for (const none of [null, '', 'nonsense', '{}', '[1,null]']) expect(parseReadings(none)).toEqual([])
    // A field left out, or one added by a later version.
    expect(parseReadings('[{"finished":3,"format":"audio"}]')).toEqual([reading(null, 3)])
  })

  it('theLatestComesFirstAndTheOnesWithoutADateLast', () => {
    const undated = reading(null, null)
    const startedOnly = reading(7, null)
    expect(latestFirst([undated, first, startedOnly, second])).toEqual([second, first, startedOnly, undated])
  })

  it('saysHowOftenAndWhen', () => {
    expect([1, 2, 3].map(readTimes)).toEqual(['Read once', 'Read twice', 'Read 3 times'])
    expect([2, 3, 4, 11, 22].map(readingForThe)).toEqual([2, 3, 4, 11, 22].map((n, i) => `Reading for the ${String(n)}${['nd', 'rd', 'th', 'th', 'nd'][i]} time`))
    expect(monthsRead([second, first])).toBe('March 2024, December 2026')
    // Twice in one month is that month once; a reading without a date says nothing.
    expect(monthsRead([second, reading(null, day(2026, 12, 1)), reading(null, null)])).toBe('December 2026')
    expect(monthsRead([reading(null, null)])).toBeNull()
  })

  it('countsTheDaysFromTheFirstToTheLast', () => {
    expect(readingDays(second)).toBe(22)
    expect(readingDays(reading(day(2026, 12, 5), day(2026, 12, 5)))).toBe(1)
    // Over a change of the clocks.
    expect(readingDays(reading(day(2026, 3, 20), day(2026, 4, 2)))).toBe(13)
    expect(readingDays(first)).toBeNull()
  })

  it('aReadingCantEndBeforeItStarts', () => {
    expect(readingProblem(reading(day(2026, 12, 5), day(2026, 12, 4)))).toBe("It can't be finished before it was started")
    expect(readingProblem(reading(day(2026, 12, 5) + 50_000, day(2026, 12, 5)))).toBeNull()
    expect(readingProblem(first)).toBeNull()
    expect(readingProblem(reading(day(2026, 12, 5), null))).toBeNull()
  })

  it('eachDatedReadingCountsInItsOwnYear', () => {
    const books = [
      book('Dune', { status: 'READ', dateRead: day(2026, 12, 27), dateStarted: day(2026, 12, 5), rating: 5, pageCount: 600 }),
      book('Emma', { status: 'READING', currentPage: 52 }), book('Caim'),
    ]
    const earlier: Record<string, Reading[]> = { Dune: [first, reading(null, null)], Emma: [reading(null, day(2024, 5, 1))] }
    const all = withReadings(books, (id) => earlier[id] ?? [])
    expect(readIn(all, 2026).map((b) => b.title)).toEqual(['Dune'])
    expect(readIn(all, 2024).map((b) => b.title)).toEqual(['Emma', 'Dune'])
    expect(all.filter((b) => b.status === 'READING')).toHaveLength(1)
    // The reading without a date is no "read without a date" of its own.
    expect(readWithoutDate(all)).toEqual([])
    expect(eachOnce(all)).toEqual(books)
  })

  it('aBookReadTwiceInAYearHasOneScore', () => {
    const dune = book('Dune', { authors: 'Frank Herbert', status: 'READ', dateRead: day(2026, 12, 27), rating: 5, pageCount: 600 })
    const emma = book('Emma', { authors: 'Jane Austen', status: 'READ', dateRead: day(2026, 6, 1), rating: 2, pageCount: 400 })
    const twice = (id: string) => (id === 'Dune' ? [reading(null, day(2026, 1, 10))] : [])
    const review = yearReview(withReadings([dune, emma], twice), 2026, null)
    expect(review.stats).toMatchObject({ books: 3, pages: 1600, averageScore: 3.5, rated: 2, topAuthors: [['Frank Herbert', 1], ['Jane Austen', 1]] })
    expect(review.favourites.map((b) => b.title)).toEqual(['Dune'])
    expect([review.longest?.title, review.shortest?.title]).toEqual(['Dune', 'Emma'])
    // The friends' card names no "most read author" for one book read twice.
    expect(cardData(review).topAuthor).toBeNull()
    // Alone in its year, a book read twice is the longest and there is no shortest.
    expect(yearReview(withReadings([dune], twice), 2026, null).shortest).toBeNull()
  })
})
