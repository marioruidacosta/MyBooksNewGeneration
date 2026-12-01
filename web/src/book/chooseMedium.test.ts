import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { chooseEbook, choosePaper } from './chooseMedium'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

function book(over: Partial<Book> = {}): Book {
  return {
    id: 'b1', isbn: null, title: 'Emma', authors: 'Jane Austen', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

let store: LibraryStore
let clock = 1000
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  clock = 1000
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0, now: () => clock })
  await store.load()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const now = () => store.book('b1') as Book

describe('choosing paper or ebook', () => {
  it('choosingEbookTakesTheBookOffItsShelfAndUndoPutsBothBack', () => {
    store.create(book({ shelfId: 's1', shelfPosition: 2, medium: 'PAPER' }))
    clock = 2000
    const undo = chooseEbook(store, now())
    expect(now()).toMatchObject({ medium: 'EBOOK', shelfId: null, shelfPosition: null })
    clock = 3000
    undo()
    expect(now()).toMatchObject({ medium: 'PAPER', shelfId: 's1', shelfPosition: 2 })
    expect(store.bookTimes('b1')).toMatchObject({ shelf_id: 3000, shelf_position: 3000 })
  })

  it('undoLeavesANewerChoiceAlone', () => {
    store.create(book({ shelfId: 's1', shelfPosition: 2, medium: 'PAPER' }))
    clock = 2000
    const undo = chooseEbook(store, now())
    clock = 2500
    // A file was added meanwhile: going back to Paper would remove it.
    store.edit('books', 'b1', { medium: 'EBOOK' }, { restamp: ['medium'] })
    clock = 3000
    undo()
    expect(now()).toMatchObject({ medium: 'EBOOK', shelfId: null })
  })

  it('choosingPaperForgetsTheEbookAndKeepsAFormerShelf', () => {
    store.create(book({ shelfId: 's1', shelfPosition: 2 }))
    const forget = vi.spyOn(store, 'forgetEbook')
    choosePaper(store, now())
    expect(now()).toMatchObject({ medium: 'PAPER', shelfId: 's1', shelfPosition: 2 })
    expect(forget).toHaveBeenCalledWith('b1')
  })
})
