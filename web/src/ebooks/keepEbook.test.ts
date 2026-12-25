import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Found } from '../add/lookup'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { isPaperForSure, keepEbook } from './keepEbook'
import { openShelf, type EbookShelf } from './shelf'
import { minimalEpub } from './testZip'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

function book(over: Partial<Book> = {}): Book {
  return {
    id: 'b1', isbn: null, title: 'Os Maias', authors: 'Eça de Queirós', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const found: Found = {
  isbn: '9789722039994', title: 'Os Maias', authors: ['Eça de Queirós'], publisher: null, year: null, pages: null, coverUrl: null, description: null,
}
const file = () => new File([minimalEpub()], 'maias.epub')

let store: LibraryStore
let shelf: EbookShelf
let persist: ReturnType<typeof vi.fn>
let clock = 1000
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  clock = 1000
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0, now: () => clock++ })
  await store.load()
  shelf = (await openShelf('u1'))!
  persist = vi.fn(async () => true)
  Object.defineProperty(navigator, 'storage', { value: { persist }, configurable: true })
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const keep = (existing?: Book, read = false) => keepEbook(store, shelf, file(), found, existing, read)

describe('keeping an ebook', () => {
  it('aNewBookIsToReadAndAnEbook', async () => {
    const id = await keep()
    expect(store.book(id)).toMatchObject({
      title: 'Os Maias', authors: 'Eça de Queirós', isbn: '9789722039994', status: 'TO_READ', medium: 'EBOOK', dateStarted: null,
    })
    expect(await shelf.info(id)).toMatchObject({ name: 'maias.epub' })
  })

  it('readingItNowMovesItToReading', async () => {
    const id = await keep(undefined, true)
    expect(store.book(id)?.status).toBe('READING')
    expect(store.book(id)?.dateStarted).not.toBeNull()
  })

  it('aNewBookIsNotTakenForOneWithTheSameTitleAndNoAuthor', async () => {
    store.create(book({ authors: '' }))
    const id = await keepEbook(store, shelf, file(), { ...found, isbn: null, authors: [] }, undefined, false)
    expect(id).not.toBe('b1')
    expect(store.books()).toHaveLength(2)
  })

  it('aBookThereKeepsItsStatusUnlessItIsReadNow', async () => {
    for (const [status, after] of [['TO_READ', 'READING'], ['WISHLIST', 'READING'], ['READ', 'READ'], ['READING', 'READING']] as const) {
      const id = `b-${status}`
      store.create(book({ id, status, dateRead: status === 'READ' ? 5 : null }))
      expect(await keep(store.book(id))).toBe(id)
      expect(store.book(id)).toMatchObject({ status, medium: 'EBOOK' })
      await keep(store.book(id), true)
      expect(store.book(id)?.status, status).toBe(after)
    }
  })

  it('aPaperBookLeavesItsShelf', async () => {
    store.create(book({ medium: 'PAPER', shelfId: 's1', shelfPosition: 2 }))
    await keep(store.book('b1'))
    expect(store.book('b1')).toMatchObject({ medium: 'EBOOK', shelfId: null, shelfPosition: null })
    expect(await shelf.info('b1')).not.toBeNull()
  })

  it('anEbookKeepsItsFormerShelf', async () => {
    store.create(book({ medium: 'EBOOK', shelfId: 's1', shelfPosition: 2 }))
    const before = store.bookTimes('b1').medium
    await keep(store.book('b1'))
    expect(store.book('b1')).toMatchObject({ medium: 'EBOOK', shelfId: 's1' })
    expect(store.bookTimes('b1').medium).toBeGreaterThan(before)
  })

  it('aFileThatCantBeKeptLeavesEverythingAsItWas', async () => {
    store.create(book({ id: 'paper', medium: 'PAPER', shelfId: 's1', shelfPosition: 2 }))
    store.create(book({ id: 'never', shelfId: 's2', shelfPosition: 1, status: 'WISHLIST' }))
    store.create(book({ id: 'ebook', medium: 'EBOOK' }))
    vi.spyOn(store, 'ebookIds').mockReturnValue(new Set(['recorded']))
    store.create(book({ id: 'recorded', shelfId: 's3', shelfPosition: 1 }))
    vi.spyOn(shelf, 'keep').mockRejectedValue(new Error('no room'))
    for (const id of ['paper', 'never', 'ebook', 'recorded']) {
      const before = store.book(id)
      await expect(keep(store.book(id), true)).rejects.toThrow('no room')
      expect(store.book(id), id).toEqual(before)
    }
    await expect(keep(undefined, true)).rejects.toThrow('no room')
    expect(store.books().map((b) => b.id).sort()).toEqual(['ebook', 'never', 'paper', 'recorded'])
  })

  it('nothingIsWrittenUntilTheFileIsRead', async () => {
    // Reading a big file is the slow part: iOS may end the app in it, and no undo would run.
    store.create(book({ medium: 'PAPER', shelfId: 's1', shelfPosition: 2 }))
    const edit = vi.spyOn(store, 'edit')
    const create = vi.spyOn(store, 'create')
    const unreadable = new File(['x'], 'a.epub')
    vi.spyOn(FileReader.prototype, 'readAsArrayBuffer').mockImplementation(function (this: FileReader) {
      setTimeout(() => this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>))
    })
    await expect(keepEbook(store, shelf, unreadable, found, store.book('b1'), true)).rejects.toThrow()
    await expect(keepEbook(store, shelf, unreadable, found, undefined, true)).rejects.toThrow()
    expect(edit).not.toHaveBeenCalled()
    expect(create).not.toHaveBeenCalled()
  })

  it('aNewBookIsCreatedOnceItsFileIsKeptAndInOneStep', async () => {
    // Created sooner, or in steps, a slow keep could post it to the community before it is sure, or twice.
    const edit = vi.spyOn(store, 'edit')
    const create = vi.spyOn(store, 'create')
    const real = shelf.keep.bind(shelf)
    vi.spyOn(shelf, 'keep').mockImplementation(async (...args) => {
      expect(store.books()).toEqual([])
      await real(...args)
      expect(store.books()).toEqual([])
    })
    const id = await keep(undefined, true)
    expect(create).toHaveBeenCalledTimes(1)
    expect(edit).not.toHaveBeenCalled()
    expect(store.book(id)).toMatchObject({ status: 'READING', medium: 'EBOOK' })
    expect(store.book(id)?.dateStarted).not.toBeNull()
  })

  it('aBookMadePaperOrDeletedMeanwhileKeepsNoFile', async () => {
    for (const [id, change] of [
      ['paper', () => store.edit('books', 'paper', { medium: 'PAPER' })],
      ['gone', () => store.remove('books', 'gone')],
    ] as const) {
      store.create(book({ id, medium: 'EBOOK' }))
      const real = shelf.keep.bind(shelf)
      vi.spyOn(shelf, 'keep').mockImplementationOnce(async (...args) => {
        await real(...args)
        change()
      })
      await expect(keep(store.book(id)), id).rejects.toThrow()
      expect(await shelf.ids(), id).toEqual([])
    }
    expect(store.book('paper')?.medium).toBe('PAPER')
  })

  it('aPaperChoiceMeanwhileIsNotUndone', async () => {
    store.create(book({ medium: 'EBOOK' }))
    vi.spyOn(shelf, 'keep').mockImplementationOnce(async () => {
      store.edit('books', 'b1', { medium: 'PAPER' })
      throw new Error('no room')
    })
    await expect(keep(store.book('b1'))).rejects.toThrow('no room')
    expect(store.book('b1')?.medium).toBe('PAPER')
  })

  it('theFirstFileAsksToKeepTheStorage', async () => {
    await keep()
    expect(persist).toHaveBeenCalledTimes(1)
    store.create(book())
    await keep(store.book('b1'))
    expect(persist).toHaveBeenCalledTimes(1)
  })

  it('aBookDeletedMeanwhileSaysSo', async () => {
    store.create(book())
    const gone = store.book('b1')
    store.remove('books', 'b1')
    await expect(keep(gone)).rejects.toThrow('The book is no longer in your library.')
    expect(await shelf.ids()).toEqual([])
  })
})

describe('whether a book is a paper one for sure', () => {
  it('byChoiceOrOnAShelfUnlessAnEbook', () => {
    const none = new Set<string>()
    expect(isPaperForSure(book({ medium: 'PAPER' }), none)).toBe(true)
    expect(isPaperForSure(book({ shelfId: 's1' }), none)).toBe(true)
    expect(isPaperForSure(book(), none)).toBe(false)
    expect(isPaperForSure(book({ medium: 'EBOOK', shelfId: 's1' }), none)).toBe(false)
    expect(isPaperForSure(book({ shelfId: 's1' }), new Set(['b1']))).toBe(false)
  })
})
