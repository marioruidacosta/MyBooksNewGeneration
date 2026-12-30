import 'fake-indexeddb/auto'
import { strToU8 } from 'fflate'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { blobBytes } from '../io/blobBytes'
import { BackupFormatException, parseBackup } from '../io/backup'
import { backupExport } from '../io/exports'
import { parseGoodreads } from '../io/goodreads'
import { applyPlan, backupItems, goodreadsItems, planImport, type ImportSource } from '../io/importPlan'
import { deleteBooks } from '../library/deleteBooks'
import { publicFieldsDiffer, publicState } from '../share/publisher'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { mergeBooks } from '../tidy/mergeBooks'
import { readingsOf, setReadings } from './keep'
import type { Reading } from './readings'

const api: SyncApi = {
  pull: async (after) => ({ rows: [], last: after }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

const book = (id: string, over: Partial<Book> = {}): Book => ({
  id, isbn: null, title: `Book ${id}`, authors: 'Author', publisher: null, publishedYear: null, pageCount: null,
  coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 7, dateRead: null,
  dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
  lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
})

const day = (y: number, m: number, d: number) => new Date(y, m - 1, d).getTime()
const old: Reading = { started: null, finished: day(2020, 5, 3) }
const older: Reading = { started: day(2015, 1, 1), finished: day(2015, 2, 1) }

let clock = 0
const stores: LibraryStore[] = []
async function open(books: Book[] = []) {
  clock = day(2026, 1, 1)
  const store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0, now: () => clock })
  stores.push(store)
  await store.load()
  books.forEach((b) => store.create(b))
  return store
}
const the = (store: LibraryStore, id: string) => store.book(id) as Book

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
})
afterEach(async () => {
  await Promise.all(stores.splice(0).map((s) => s.close()))
})

describe('deleting and merging', () => {
  it('aDeletedBookTakesItsReadingsAndUndoBringsThemBack', async () => {
    const store = await open([book('a', { status: 'READ', dateRead: 9 })])
    setReadings(store, 'a', [old])
    const show = vi.fn()
    deleteBooks(store, [the(store, 'a')], { show } as unknown as Parameters<typeof deleteBooks>[2], 'Deleted')
    expect(readingsOf(store, 'a')).toEqual([])
    ;(show.mock.calls[0][1] as { run: () => void }).run()
    expect(readingsOf(store, 'a')).toEqual([old])
  })

  it('mergedCopiesHaveTheReadingsOfBothAndUndoPartsThem', async () => {
    const store = await open([book('keep', { status: 'READ', dateRead: old.finished }), book('drop')])
    setReadings(store, 'keep', [older])
    setReadings(store, 'drop', [old, older, { started: null, finished: 5 }])
    const { undo } = await mergeBooks(store, the(store, 'keep'), the(store, 'drop'))
    // Not the one the kept book holds itself, nor one both had.
    expect(readingsOf(store, 'keep')).toEqual([older, { started: null, finished: 5 }])
    expect(readingsOf(store, 'drop')).toEqual([])
    undo()
    expect(readingsOf(store, 'keep')).toEqual([older])
    expect(readingsOf(store, 'drop')).toEqual([old, older, { started: null, finished: 5 }])
  })

  it('aReadBookMergedWithOneBeingReadKeepsItsReading', async () => {
    const store = await open([book('keep', { status: 'READ', dateRead: old.finished })])
    clock += 1000
    store.create(book('drop', { status: 'READING', dateStarted: clock }))
    const { undo } = await mergeBooks(store, the(store, 'keep'), the(store, 'drop'))
    expect(the(store, 'keep').status).toBe('READING')
    expect(readingsOf(store, 'keep')).toEqual([old])
    undo()
    expect(the(store, 'keep')).toMatchObject({ status: 'READ', dateRead: old.finished })
    expect(readingsOf(store, 'keep')).toEqual([])
  })

  it('undoingAMergeLeavesReadingsChangedSince', async () => {
    const store = await open([book('keep', { status: 'READ', dateRead: 9 }), book('drop')])
    setReadings(store, 'drop', [old])
    const { undo } = await mergeBooks(store, the(store, 'keep'), the(store, 'drop'))
    setReadings(store, 'keep', [old, older])
    undo()
    expect(readingsOf(store, 'keep')).toEqual([old, older])
    expect(readingsOf(store, 'drop')).toEqual([old])
  })
})

describe('what friends are told', () => {
  it('aReadBookSaysWhenItWasFinished', () => {
    const b = book('s', { status: 'READ', dateRead: 5 })
    expect(publicState(b).finished_on).toBe(5)
    expect(publicState({ ...b, status: 'READING' }).finished_on).toBeNull()
    expect(publicFieldsDiffer(b, { ...b, dateRead: 6 })).toBe(false)
  })
})

describe('backups and imports', () => {
  const importing = async (store: LibraryStore, source: ImportSource) =>
    applyPlan(planImport(source, store, clock), store, {})
  const backupOf = async (store: LibraryStore) => backupItems(parseBackup(await blobBytes((await backupExport(store, clock, async () => null)).file)))
  const goodreads = (shelf: string, read = '2020/05/03') =>
    goodreadsItems(parseGoodreads(`Title,Author,Date Read,Exclusive Shelf\nDune,Frank Herbert,${read},${shelf}\n`), clock)
  const dune = (over: Partial<Book>) => book('a', { title: 'Dune', authors: 'Frank Herbert', ...over })

  it('aBackupCarriesTheReadingsToAnotherLibrary', async () => {
    const store = await open([book('a', { title: 'Dune', status: 'READ', dateRead: 9 }), book('b', { title: 'Emma' })])
    setReadings(store, 'a', [old, older])
    const source = await backupOf(store)
    const other = await open()
    await importing(other, source)
    const [a, b] = ['Dune', 'Emma'].map((t) => other.books().find((x) => x.title === t) as Book)
    expect(readingsOf(other, a.id)).toEqual([old, older])
    expect(readingsOf(other, b.id)).toEqual([])
  })

  it('aBackupPutsBackTheReadingsItHasButNotOverNewerOnes', async () => {
    const store = await open([dune({ status: 'READ', dateRead: 9 })])
    setReadings(store, 'a', [old])
    clock += 1000
    const source = await backupOf(store)
    const other = await open([dune({ status: 'READ', dateRead: 9 })])
    clock += 1000
    await importing(other, source)
    expect(readingsOf(other, 'a')).toEqual([old])
    // Read again since the backup was made: that stays, and so does the reading before it.
    clock += 1000
    other.edit('books', 'a', { status: 'READING', date_read: null, date_started: clock })
    setReadings(other, 'a', [{ started: null, finished: 9 }, old])
    await importing(other, source)
    expect(the(other, 'a').status).toBe('READING')
    expect(readingsOf(other, 'a')).toEqual([old, { started: null, finished: 9 }])
  })

  it('anOlderBackupLeavesTheReadingsAndKeepsTheOneItTakesAway', async () => {
    const store = await open([dune({ status: 'READ', dateRead: 9 }), book('b', { title: 'Emma', status: 'READING', dateStarted: clock })])
    setReadings(store, 'b', [{ started: day(2020, 4, 1), finished: old.finished }, older])
    const source = backupItems(parseBackup(strToU8(JSON.stringify({
      version: 1, exportedAt: clock + 1000,
      books: [
        { title: 'Dune', authors: 'Frank Herbert', status: 'TO_READ' },
        { title: 'Emma', authors: 'Author', status: 'READ', dateRead: old.finished },
      ],
    }))))
    await importing(store, source)
    expect(the(store, 'a')).toMatchObject({ status: 'TO_READ', dateRead: null })
    expect(readingsOf(store, 'a')).toEqual([{ started: null, finished: 9 }])
    // Its own reading now, so no longer an earlier one too.
    expect(the(store, 'b')).toMatchObject({ status: 'READ', dateRead: old.finished })
    expect(readingsOf(store, 'b')).toEqual([older])
  })

  it('goodreadsOlderDateDoesNotEndOrReplaceALaterReading', async () => {
    for (const now of [
      { status: 'READ' as const, dateRead: day(2026, 1, 1) }, { status: 'READING' as const, dateStarted: day(2026, 1, 1), currentPage: 5 },
      { status: 'TO_READ' as const },
    ]) {
      const store = await open([dune(now)])
      setReadings(store, 'a', [{ started: null, finished: day(2020, 5, 3) + 3_600_000 }])
      clock += 1000
      await importing(store, goodreads('read'))
      expect(the(store, 'a')).toMatchObject(now)
      expect(readingsOf(store, 'a')).toHaveLength(1)
    }
  })

  it('onlyABackupWithReadingsSaysAnythingOfThem', () => {
    const out = parseBackup(strToU8('{"version":1,"books":[{"title":"A","readings":[{"finished":5}]},{"title":"B"},{"title":"C","readings":[]}]}'))
    expect([...out.readings]).toEqual([[out.books[0].id, [{ started: null, finished: 5 }]], [out.books[2].id, []]])
    expect(() => parseBackup(strToU8('{"version":1,"books":[{"title":"A","readings":[{"finished":"x"}]}]}'))).toThrow(BackupFormatException)
  })
})
