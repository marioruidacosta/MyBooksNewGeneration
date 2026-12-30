import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { statusChange } from '../book/status'
import { rowKey, type SyncApi } from '../sync/api'
import { rowToBook } from '../sync/codec'
import type { Book, Status } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { addReading, changeReading, everyReading, keepReading, readingsOf, stopReadingAgain, takeBack } from './keep'

const sync: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const day = 86_400_000
const r = (started: number | null, finished: number | null) => ({ started: started === null ? null : started * day, finished: finished === null ? null : finished * day })

let store: LibraryStore
let n = 0
beforeEach(async () => {
  store = new LibraryStore({ api: sync, owner: `keep-${String(n++)}`, pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(() => store.close())

const add = (over: Partial<Book> = {}) =>
  store.create({
    ...rowToBook({ table: 'books', id: 'b', fields: { title: 'Dune' }, times: {} }), pageCount: 300, currentPage: 300, progressPercent: 100,
    status: 'READ', dateStarted: 5 * day, dateRead: 20 * day, ...over,
  })
const own = () => {
  const b = store.book('b') as Book
  return [b.status, b.dateStarted === null ? null : b.dateStarted / day, b.dateRead === null ? null : b.dateRead / day]
}
const move = (status: Status, now = 100) => {
  const book = store.book('b') as Book
  keepReading(store, book, status)
  store.edit('books', 'b', statusChange(book, status, now * day))
}
const earlier = () => readingsOf(store, 'b')

// The same cases as the app's KeptReadingsTest.
describe('every reading is kept', () => {
  it('readingAgainKeepsTheReadingBefore', () => {
    add()
    expect(earlier()).toEqual([])
    move('READING')
    expect(own()).toEqual(['READING', 100, null])
    expect(earlier()).toEqual([r(5, 20)])
    move('READ', 130)
    move('READING', 130)
    expect(earlier()).toEqual([r(100, 130), r(5, 20)])
  })

  it('everyWayOutOfReadKeepsIt', () => {
    for (const status of ['READING', 'TO_READ', 'DID_NOT_FINISH', 'WISHLIST'] as Status[]) {
      add()
      move(status)
      expect(earlier(), status).toEqual([r(5, 20)])
      // Between others, nothing is kept.
      move('TO_READ')
      expect(earlier(), status).toEqual([r(5, 20)])
      changeReading(store, 'b', r(5, 20), null)
    }
    // Read on a day that isn't known: read all the same.
    add({ dateStarted: null, dateRead: null })
    move('READING')
    expect(earlier()).toEqual([r(null, null)])
  })

  it('undoTakesTheKeptReadingBack', () => {
    add()
    const before = store.book('b') as Book
    move('TO_READ')
    takeBack(store, before)
    expect(earlier()).toEqual([])
    expect(store.pref('readings.b')).toBeNull()
  })

  it('stopPutsTheBookBackInRead', () => {
    add()
    addReading(store, 'b', r(null, 10))
    move('READING')
    store.edit('books', 'b', { current_page: 52, progress_percent: 17 })
    stopReadingAgain(store, 'b')
    expect(own()).toEqual(['READ', 5, 20])
    expect(store.book('b')).toMatchObject({ currentPage: 300, progressPercent: 100 })
    expect(earlier()).toEqual([r(null, 10)])
  })

  it('stopIsNothingForABookReadForTheFirstTime', () => {
    add({ status: 'READING', dateRead: null })
    stopReadingAgain(store, 'b')
    expect(own()).toEqual(['READING', 5, null])
  })

  it('theBookHoldsItsLatestReadingWhateverIsAddedOrChanged', () => {
    add()
    addReading(store, 'b', r(null, 10))
    expect(own()).toEqual(['READ', 5, 20])
    expect(earlier()).toEqual([r(null, 10)])
    // Later than the book's own: they change places.
    addReading(store, 'b', r(28, 30))
    expect(own()).toEqual(['READ', 28, 30])
    expect(earlier()).toEqual([r(5, 20), r(null, 10)])
    changeReading(store, 'b', r(28, 30), r(null, 15))
    expect(own()).toEqual(['READ', 5, 20])
    expect(earlier()).toEqual([r(null, 15), r(null, 10)])
    // Deleted: the one before takes its place.
    changeReading(store, 'b', r(5, 20), null)
    expect(own()).toEqual(['READ', null, 15])
    changeReading(store, 'b', r(null, 10), null)
    expect(earlier()).toEqual([])
    // The only one stays: the book is Read.
    changeReading(store, 'b', r(null, 15), null)
    expect(own()).toEqual(['READ', null, 15])
  })

  it('aBookBeingReadKeepsItsOwnStart', () => {
    add({ status: 'READING', dateStarted: 90 * day, dateRead: null, currentPage: 52 })
    addReading(store, 'b', r(null, 10))
    expect(own()).toEqual(['READING', 90, null])
    expect(store.book('b')?.currentPage).toBe(52)
  })

  /** Started and finished on one day, but with the later time first: finished when it was started. */
  it('aReadingOfOneDayStartsNoLaterThanItEnds', () => {
    add()
    addReading(store, 'b', { started: 2 * day + 9, finished: 2 * day })
    expect(earlier()).toEqual([r(2, 2)])
  })

  it('everyReadingCountsForTheNumbers', () => {
    add()
    addReading(store, 'b', r(null, 10))
    addReading(store, 'b', r(null, null))
    expect(everyReading(store).map((b) => (b.dateRead ?? 0) / day)).toEqual([20, 10])
  })
})
