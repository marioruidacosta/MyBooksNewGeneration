import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import {
  CHALLENGE_PREFIX, datedPace, datedProblem, datesText, parseDatedChallenge, readBetween, storedDatedChallenge, type DatedChallenge,
} from './datedChallenge'

const summer: DatedChallenge = { id: 'c1', name: 'Summer', goal: 10, start: '2027-06-01', end: '2027-08-31' }

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: `Book ${id}`, authors: 'Author', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'READ', rating: null, notes: '', dateAdded: 0, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null,
    seriesNumber: null, lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

/** Noon on [day] where the test runs, as a read date. */
const at = (day: string) => new Date(`${day}T12:00:00`).getTime()

describe('dated challenges', () => {
  it('isStoredAsOnePreferenceAndReadBack', () => {
    const value = storedDatedChallenge(summer)
    expect(JSON.parse(value)).toEqual({ name: 'Summer', goal: 10, start: '2027-06-01', end: '2027-08-31' })
    expect(parseDatedChallenge(CHALLENGE_PREFIX + 'c1', value)).toEqual(summer)
    // Unreadable values, or a removed one, are no challenge.
    expect(parseDatedChallenge(CHALLENGE_PREFIX + 'c1', '')).toBeNull()
    expect(parseDatedChallenge(CHALLENGE_PREFIX + 'c1', '{"name":"x","goal":3,"start":"2027-09-01","end":"2027-08-01"}')).toBeNull()
    expect(parseDatedChallenge('bookcase.c1', value)).toBeNull()
  })

  it('countsTheBooksFinishedFromTheFirstToTheLastDay', () => {
    const books = [
      book('before', { dateRead: at('2027-05-31') }),
      book('first', { dateRead: at('2027-06-01') }),
      book('last', { dateRead: at('2027-08-31') }),
      book('after', { dateRead: at('2027-09-01') }),
      book('reading', { status: 'READING', dateRead: at('2027-07-01') }),
    ]
    expect(readBetween(books, summer).map((b) => b.id).sort()).toEqual(['first', 'last'])
  })

  it('paceIsEvenFromStartToEnd', () => {
    // 92 days; on 16 July (day 46) 10 books means 5 by now.
    expect(datedPace(summer, 5, new Date(2027, 6, 16))).toEqual({ kind: 'on_track' })
    expect(datedPace(summer, 7, new Date(2027, 6, 16))).toEqual({ kind: 'ahead', books: 2 })
    expect(datedPace(summer, 3, new Date(2027, 6, 16))).toEqual({ kind: 'behind', books: 2 })
    expect(datedPace(summer, 0, new Date(2027, 4, 1))).toEqual({ kind: 'upcoming' })
    expect(datedPace(summer, 4, new Date(2027, 8, 1))).toEqual({ kind: 'ended', short: 6 })
    expect(datedPace(summer, 10, new Date(2027, 6, 1))).toEqual({ kind: 'complete' })
  })

  it('saysWhatIsWrongWithWhatWasTyped', () => {
    expect(datedProblem(' Summer ', '10', '2027-06-01', '2027-08-31')).toEqual({ name: 'Summer', goal: 10, start: '2027-06-01', end: '2027-08-31' })
    expect(datedProblem('', '10', '2027-06-01', '2027-08-31')).toEqual({ problem: 'Give the challenge a name' })
    expect(datedProblem('Summer', '0', '2027-06-01', '2027-08-31')).toEqual({ problem: 'Enter a number of books from 1 to 999' })
    expect(datedProblem('Summer', '10', '', '2027-08-31')).toEqual({ problem: 'Choose the first and the last day' })
    expect(datedProblem('Summer', '10', '2027-09-01', '2027-08-31')).toEqual({ problem: 'The last day comes after the first' })
  })

  it('showsItsDates', () => {
    expect(datesText(summer)).toBe('1 Jun – 31 Aug 2027')
    expect(datesText({ ...summer, end: '2028-01-15' })).toBe('1 Jun 2027 – 15 Jan 2028')
  })
})
