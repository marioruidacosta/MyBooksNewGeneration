import { describe, expect, it } from 'vitest'
import { rowToBook } from '../sync/codec'
import type { Book } from '../sync/model'
import { finishedChange, statusChange, statusDates } from './status'

const book = (over: Partial<Book>): Book => ({
  ...rowToBook({ table: 'books', id: 'b', fields: { title: 'Dune' }, times: {} }), pageCount: 300, ...over,
})

describe('a book read again', () => {
  it('startsAgainFromTheBeginningToday', () => {
    const read = book({ status: 'READ', dateStarted: 5, dateRead: 9, currentPage: 300, progressPercent: 100 })
    expect(statusChange(read, 'READING', 99))
      .toEqual({ status: 'READING', date_read: null, date_started: 99, current_page: null, progress_percent: 0 })
  })
})

describe('a book that was not finished', () => {
  it('keepsItsStartAndThePageReached', () => {
    const reading = book({ status: 'READING', dateStarted: 5, currentPage: 120, progressPercent: 40 })
    expect(statusChange(reading, 'DID_NOT_FINISH', 99)).toEqual({ status: 'DID_NOT_FINISH' })
    expect(statusDates({ ...reading, status: 'DID_NOT_FINISH' }, 'READING', 99))
      .toMatchObject({ dateStarted: 5, currentPage: 120, progressPercent: 40, dateRead: null })
  })

  it('forgetsTheReadDateAndTheLastPageOfABookThatWasRead', () => {
    const read = book({ status: 'READ', dateRead: 9, currentPage: 300, progressPercent: 100 })
    expect(statusChange(read, 'DID_NOT_FINISH', 99))
      .toEqual({ status: 'DID_NOT_FINISH', date_read: null, current_page: null, progress_percent: null })
    expect(statusDates({ ...read, status: 'DID_NOT_FINISH' }, 'READ', 99))
      .toMatchObject({ dateRead: null, currentPage: null, progressPercent: null })
  })

  it('goesOnWhereItStoppedWhenReadAgain', () => {
    const stopped = book({ status: 'DID_NOT_FINISH', dateStarted: 5, currentPage: 120, progressPercent: 40 })
    expect(statusChange(stopped, 'READING', 99)).toEqual({ status: 'READING' })
  })
})

describe('a book finished on a day that is told', () => {
  const reading = book({ status: 'READING', dateStarted: 50, currentPage: 120, progressPercent: 40 })

  it('hasThatDayAndIsReadToTheEnd', () => {
    expect(finishedChange(reading, 70, 99)).toEqual({ status: 'READ', date_read: 70, current_page: 300, progress_percent: 100 })
  })

  it('aStartAfterThatDayGoes', () => {
    expect(finishedChange(reading, 30, 99)).toMatchObject({ date_read: 30, date_started: null })
  })

  it('withoutADayItHasNone', () => {
    expect(finishedChange(reading, null, 99)).toEqual({ status: 'READ', current_page: 300, progress_percent: 100 })
  })
})
