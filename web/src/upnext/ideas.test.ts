import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { ideasFromShelves } from './ideas'

const DAY = 86_400_000
const NOW = new Date(2026, 11, 29, 12).getTime()

function book(title: string, over: Partial<Book> = {}): Book {
  return {
    id: title, title, authors: '', status: 'TO_READ', rating: null, dateAdded: NOW - DAY, dateRead: null, dateStarted: null,
    series: null, seriesNumber: null, lentTo: null, deleted: false, ...over,
  } as Book
}
const read = (title: string, over: Partial<Book> = {}) => book(title, { status: 'READ', dateRead: NOW - 10 * DAY, ...over })
const inSeries = (series: string, seriesNumber: string | null) => ({ series, seriesNumber })
const said = (books: Book[], chosen: string[] = []) => ideasFromShelves(books, chosen, NOW).map((i) => `${i.book.title}: ${i.reason}`)

// The same cases as the app's ShelfIdeasTest.
describe('ideas from your shelves', () => {
  it('theNextBookOfASeriesBeingRead', () => {
    const books = [
      read('Dune', inSeries('Dune', '1')), book('Messiah', inSeries('dune', '2')), book('Children', inSeries('Dune', '3')),
    ]
    expect(said(books)).toEqual(['Messiah: Next in dune'])
  })

  it('theBookBeingReadNowCountsAsReached', () => {
    const books = [book('One', { ...inSeries('Saga', '1'), status: 'READING', dateStarted: NOW }), book('Two', inSeries('Saga', '2'))]
    expect(said(books)).toEqual(['Two: Next in Saga'])
  })

  it('aBookOfSeveralNumbersReachesItsLast', () => {
    expect(said([read('Box', inSeries('Saga', '1-3')), book('Four', inSeries('Saga', '4'))])).toEqual(['Four: Next in Saga'])
    expect(said([read('Two', inSeries('Saga', '2')), book('Half', inSeries('Saga', '2.5')), book('Three', inSeries('Saga', '3'))])).toEqual(['Half: Next in Saga'])
  })

  it('aLaterBookOfASeriesIsNoIdeaBeforeTheOnesInBetween', () => {
    const old = { dateAdded: NOW - 900 * DAY, authors: 'Ana' }
    const books = [read('One', { ...inSeries('Saga', '1'), authors: 'Ana', rating: 5 }), book('Three', { ...inSeries('Saga', '3'), ...old })]
    expect(said(books)).toEqual([])
    expect(said([book('Second', { ...inSeries('Other', '2'), ...old })])).toEqual([])
  })

  it('anUnreadBookByAnAuthorGivenFiveStars', () => {
    const books = [
      read('Emma', { authors: 'Jane Austen', rating: 5 }), read('Solaris', { authors: 'Stanisław Lem', rating: 4 }),
      book('Persuasion', { authors: 'Austen Jane, A Translator' }), book('Eden', { authors: 'Stanisław Lem' }),
    ]
    expect(said(books)).toEqual(['Persuasion: You gave Austen Jane 5 stars'])
  })

  it('theBookWaitingLongestWhenItIsThreeMonthsOrMore', () => {
    const books = [
      book('Later', { dateAdded: new Date(2024, 0, 5).getTime() }), book('Os Maias', { dateAdded: new Date(2023, 2, 14).getTime() }),
      book('New', { dateAdded: NOW - 89 * DAY }),
    ]
    expect(said(books)).toEqual(['Os Maias: Waiting since March 2023', 'Later: Waiting since January 2024'])
  })

  it('oneOfEachKindFirstAndThreeAtMost', () => {
    const old = (year: number) => ({ dateAdded: new Date(year, 5, 1).getTime() })
    const books = [
      read('A1', { ...inSeries('A', '1'), dateRead: NOW - DAY }), book('A2', inSeries('A', '2')),
      read('B1', { ...inSeries('B', '1'), dateRead: NOW - 5 * DAY }), book('B2', inSeries('B', '2')),
      read('Emma', { authors: 'Jane Austen', rating: 5 }), book('Persuasion', { authors: 'Jane Austen' }),
      book('Old', { authors: 'X', ...old(2020) }), book('Older', { authors: 'Y', ...old(2019) }),
    ]
    expect(said(books)).toEqual(['A2: Next in A', 'Persuasion: You gave Jane Austen 5 stars', 'Older: Waiting since June 2019'])
    // Without the other kinds, the series read last comes first.
    expect(said(books.slice(0, 4))).toEqual(['A2: Next in A', 'B2: Next in B'])
  })

  it('oneBookOfEachAuthor', () => {
    const old = { authors: 'Jane Austen', dateAdded: NOW - 400 * DAY }
    expect(said([read('Emma', { authors: 'Jane Austen', rating: 5 }), book('Persuasion', old), book('Sanditon', old)])).toHaveLength(1)
    // Books without an author aren't by the same one.
    expect(said([book('P', { ...old, authors: '' }), book('Q', { ...old, authors: '' })])).toHaveLength(2)
  })

  it('notWhatIsChosenLentOrNotToRead', () => {
    const old = { dateAdded: NOW - 400 * DAY }
    const books = [
      book('Chosen', old), book('Lent', { ...old, lentTo: 'Ana' }), book('Wish', { ...old, status: 'WISHLIST' }),
      book('Stopped', { ...old, status: 'DID_NOT_FINISH' }), book('Gone', { ...old, deleted: true }),
    ]
    expect(said(books, ['Chosen'])).toEqual([])
  })
})
