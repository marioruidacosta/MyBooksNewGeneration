import { describe, expect, it } from 'vitest'
import type { Book } from '../sync/model'
import { gapsText, seriesBooks, seriesGaps } from './series'

// The same cases as the app's CollectionsTest.
describe('a series', () => {
  it('isMissingTheWholeNumbersUpToItsHighest', () => {
    expect(seriesGaps(['1', '2', '4'])).toEqual([3])
    expect(seriesGaps(['1', '2', '3'])).toEqual([])
    expect(seriesGaps(['3'])).toEqual([1, 2])
    expect(seriesGaps(['1-3', '5'])).toEqual([4])
    expect(seriesGaps(['1', '2.5', '3', null, ''])).toEqual([2])
    expect(seriesGaps([null, '0', 'x', '2.5'])).toEqual([])
    expect(seriesGaps(['1', '1984'])).toEqual([])
    expect(seriesGaps([])).toEqual([])
  })

  it('missingNumbersInARowAreSaidTogether', () => {
    expect(gapsText([3])).toBe('3')
    expect(gapsText([1, 2, 5])).toBe('1, 2, 5')
    expect(gapsText([1, 2, 3, 4, 7])).toBe('1 to 4, 7')
  })

  it('itsBooksComeInOrder', () => {
    const b = (title: string, series: string | null, seriesNumber: string | null, deleted = false) => ({ title, series, seriesNumber, deleted }) as Book
    const books = [b('Ten', 'Dune', '10'), b('Tales', 'dune', null), b('Two', 'Dune', '2'), b('Other', 'Emma', '1'), b('Gone', 'Dune', '1', true), b('Half', 'Dune', '2.5')]
    expect(seriesBooks(books, 'Dune').map((x) => x.title)).toEqual(['Two', 'Half', 'Ten', 'Tales'])
  })
})
