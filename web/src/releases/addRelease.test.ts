import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createBook } from '../add/addBook'
import type { Found, Lookup } from '../add/lookup'
import { rowKey, type SyncApi } from '../sync/api'
import { LibraryStore } from '../sync/store'
import { addRelease } from './addRelease'
import type { ReleaseBook } from './releasesClient'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const release: ReleaseBook = {
  id: 'r1', isbn: '9789893805305', title: 'Mapa de vida', authors: ['Lídia Bregieiro', 'Ana'], translators: ['Rui'], publisher: 'Moonlight', place: 'Lisboa',
  year: 2025, genre: 'philosophy', link: null, cover: 'https://rnod.bnportugal.gov.pt/x',
}
const found = (over: Partial<Found> = {}): Found => ({
  isbn: '9789893805305', title: 'MAPA', authors: ['Outro'], publisher: 'Outra', year: 1999, pages: 200, coverUrl: 'https://c/1.jpg', description: 'Sobre a vida', ...over,
})

let store: LibraryStore
let answer: (f: Found | null) => void
let fail: (e: Error) => void
const lookup: Lookup = {
  lookupIsbn: vi.fn(() => new Promise<Found | null>((resolve, reject) => {
    answer = resolve
    fail = reject
  })),
  searchTitle: async () => [],
}
const settled = () => new Promise((r) => setTimeout(r))

beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
  vi.mocked(lookup.lookupIsbn).mockClear()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const add = (status: 'TO_READ' | 'WISHLIST' = 'TO_READ') => addRelease(store, release, status, lookup)

describe('adding a new book', () => {
  it('isWhatTheListSaysInTheStatusChosen', () => {
    createBook(store, found({ isbn: null, title: 'Other', authors: ['LIDIA Bregieiro'] }))
    const { id, added } = add('WISHLIST')
    expect(added).toBe(true)
    expect(store.book(id)).toMatchObject({
      title: 'Mapa de vida', authors: 'LIDIA Bregieiro, Ana', isbn: '9789893805305', publisher: 'Moonlight', publishedYear: 2025, status: 'WISHLIST',
      // The published cover; the app then keeps its own copy (covers/keepCovers).
      coverUrl: 'https://rnod.bnportugal.gov.pt/x', description: null, medium: null,
    })
    expect(lookup.lookupIsbn).toHaveBeenCalledWith('9789893805305')
  })

  it('onceOnly', () => {
    const first = add()
    const again = add('WISHLIST')
    expect(again).toMatchObject({ id: first.id, added: false })
    again.undo()
    expect(store.books()).toHaveLength(1)
    expect(store.book(first.id)?.status).toBe('TO_READ')
    expect(lookup.lookupIsbn).toHaveBeenCalledTimes(1)
  })

  it('notWhatTheLibraryHas', () => {
    const id = createBook(store, found({ title: 'Mapa de vida: o destino', authors: ['Bregieiro Lídia'] }))
    expect(add()).toMatchObject({ id, added: false })
    expect(store.books()).toHaveLength(1)
  })

  it('thenWhatIsMissingIsFilled', async () => {
    const { id } = add()
    answer(found())
    await settled()
    expect(store.book(id)).toMatchObject({
      title: 'Mapa de vida', publisher: 'Moonlight', publishedYear: 2025, pageCount: 200, coverUrl: 'https://rnod.bnportugal.gov.pt/x', description: 'Sobre a vida',
    })
  })

  it('withoutAPublishedCoverTheLookupsIsUsed', async () => {
    const { id } = addRelease(store, { ...release, cover: null }, 'TO_READ', lookup)
    answer(found())
    await settled()
    expect(store.book(id)?.coverUrl).toBe('https://c/1.jpg')
  })

  it('neverOverTheServersLimits', async () => {
    const { id } = add()
    answer(found({ description: 'x'.repeat(20_001), coverUrl: `https://c/${'x'.repeat(500)}`, edition: 'e'.repeat(101) }))
    await settled()
    expect(store.book(id)).toMatchObject({ description: null, coverUrl: 'https://rnod.bnportugal.gov.pt/x', edition: null, pageCount: 200 })
  })

  it('aLookupThatFindsNothingOrFailsChangesNothing', async () => {
    const { id } = add()
    const before = store.book(id)
    answer(null)
    await settled()
    expect(store.book(id)).toEqual(before)
    store.remove('books', id)
    const second = add()
    fail(new Error('offline'))
    await settled()
    expect(store.book(second.id)).toMatchObject({ coverUrl: 'https://rnod.bnportugal.gov.pt/x' })
  })

  it('aBookDeletedMeanwhileStaysDeleted', async () => {
    const { id } = add()
    store.remove('books', id)
    answer(found())
    await settled()
    expect(store.book(id)).toBeUndefined()
    expect(store.books()).toEqual([])
  })

  it('undoTakesItBackOutBeforeAndAfterTheLookup', async () => {
    const first = add()
    first.undo()
    answer(found())
    await settled()
    expect(store.books()).toEqual([])
    const second = add()
    answer(found())
    await settled()
    second.undo()
    expect(store.books()).toEqual([])
    second.undo()
    expect(store.books()).toEqual([])
  })

  it('anotherVolumeCanBeAdded', () => {
    const first = add()
    const second = addRelease(store, { ...release, id: 'other', isbn: '9789720000999' }, 'TO_READ', lookup)
    expect(second.added).toBe(true)
    expect(second.id).not.toBe(first.id)
    expect(store.books()).toHaveLength(2)
  })

  it('thePublisherIsCleanAndNoneIsFilled', async () => {
    const { id } = addRelease(store, { ...release, publisher: 's.n.]' }, 'TO_READ', lookup)
    expect(store.book(id)?.publisher).toBeNull()
    answer(found({ publisher: 'Antígona' }))
    await settled()
    expect(store.book(id)?.publisher).toBe('Antígona')
    expect(store.book(addRelease(store, { ...release, isbn: '9789720000998', publisher: '[Caminho]' }, 'TO_READ', lookup).id)?.publisher).toBe('Caminho')
  })

  it('undoSaysWhetherItDid', async () => {
    const first = add()
    expect(first.undo()).toBe(true)
    const second = add()
    store.edit('books', second.id, { rating: 4 })
    expect(second.undo()).toBe(false)
    expect(store.book(second.id)).toBeDefined()
  })

  it('undoLeavesABookUsedOnThePhone', () => {
    const { id, undo } = add()
    vi.spyOn(store, 'hasPhoneData').mockImplementation((b) => b === id)
    expect(undo()).toBe(false)
    expect(store.book(id)).toBeDefined()
  })

  it('undoLeavesABookChangedSince', async () => {
    for (const change of [
      { status: 'READING' }, { rating: 4 }, { notes: 'mine' }, { tags: ['x'] }, { shelf_id: 's1' }, { medium: 'EBOOK' }, { publisher: 'Corrected' }, { review: 'r' },
    ]) {
      const { id, undo } = add()
      answer(found())
      await settled()
      store.edit('books', id, change)
      undo()
      expect(store.book(id), JSON.stringify(change)).toBeDefined()
      store.remove('books', id)
    }
    const { id, undo } = add()
    store.createQuote({ id: 'q', bookId: id, text: 'x', page: null, dateAdded: 1, position: null, deleted: false })
    undo()
    expect(store.book(id)).toBeDefined()
  })
})
