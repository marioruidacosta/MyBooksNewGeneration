import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { NotFoundWithErrors, type Found, type Lookup } from '../add/lookup'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ScanSession } from './session'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

const DUNE = '9780441013593'
const EMMA = '9780141439587'
const UNKNOWN = '9789720000000'
const OFFLINE = '9789720046857'

const found = (isbn: string, title: string, authors: string): Found => ({
  isbn, title, authors: [authors], publisher: null, year: null, pages: null, coverUrl: null, description: null,
})

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: `Book ${id}`, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

let online = false
const lookup: Lookup = {
  lookupIsbn: vi.fn(async (isbn: string) => {
    if (isbn === DUNE) return found(DUNE, 'Dune', 'Frank Herbert')
    if (isbn === EMMA) return found(EMMA, 'Emma', 'Jane Austen')
    if (isbn === OFFLINE) {
      if (online) return found(OFFLINE, 'Solaris', 'Stanisław Lem')
      throw new Error('offline')
    }
    if (isbn === UNKNOWN) throw new NotFoundWithErrors()
    return null
  }),
  searchTitle: async () => [],
}

let store: LibraryStore
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  online = false
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  await store.close()
})

const result = (s: ScanSession, isbn: string) => s.items().find((i) => i.isbn === isbn)?.result
const byIsbn = (isbn: string) => store.books().find((b) => b.isbn === isbn)

describe('a scan session (the app’s batch scan, one for one)', () => {
  it('aFoundBookWaitsForAddAndIsNeverAddedByItself', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    expect(result(s, DUNE)).toBe('found')
    expect(s.items()[0].found?.title).toBe('Dune')
    expect(byIsbn(DUNE)).toBeUndefined()
    await s.confirm(DUNE)
    expect(result(s, DUNE)).toBe('added')
    expect(byIsbn(DUNE)?.title).toBe('Dune')
  })

  it('skipLeavesTheBookOut', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    s.skip(DUNE)
    expect(result(s, DUNE)).toBe('skipped')
    await s.confirm(DUNE)
    expect(byIsbn(DUNE)).toBeUndefined()
    await s.scanned(EMMA)
    s.skip(EMMA)
    expect(result(s, EMMA)).toBe('skipped')
  })

  it('aBookSkippedOrUndoneIsOfferedAgainWhenScannedAgain', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    s.skip(DUNE)
    await s.scanned(EMMA)
    expect(await s.scanned(DUNE)).toBe(true)
    expect(result(s, DUNE)).toBe('found')
    // Listed once, as the newest scan.
    expect(s.items().map((i) => i.isbn)).toEqual([DUNE, EMMA])
    s.confirm(DUNE)
    s.undo(DUNE)
    expect(result(s, DUNE)).toBe('undone')
    expect(await s.scanned(DUNE)).toBe(true)
    expect(result(s, DUNE)).toBe('found')
    // One still waiting for its answer is not looked up again.
    expect(await s.scanned(DUNE)).toBe(false)
  })

  it('aFoundBookIsAddedToTheChosenShelfNewestFirst', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    await s.confirm(DUNE)
    await s.scanned(EMMA)
    await s.confirm(EMMA, 'WISHLIST')
    expect(s.items().map((i) => i.isbn)).toEqual([EMMA, DUNE])
    expect(byIsbn(DUNE)?.status).toBe('TO_READ')
    expect(byIsbn(EMMA)?.status).toBe('WISHLIST')
    expect(result(s, DUNE)).toBe('added')
  })

  it('anOwnedBookIsNotAddedAgainAndTheSameIsbnIsListedOnce', async () => {
    store.create(book('d', { isbn: DUNE, title: 'Dune', status: 'READ' }))
    const s = new ScanSession(store, lookup)
    expect(await s.scanned(DUNE)).toBe(true)
    expect(result(s, DUNE)).toBe('have')
    expect(await s.scanned(DUNE)).toBe(false)
    expect(store.books()).toHaveLength(1)
  })

  it('anotherEditionOfABookYouOwnSaysSo', async () => {
    store.create(book('d', { isbn: '9780340960196', title: 'DUNE: a novel', authors: 'Frank Herbert, A Translator' }))
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    expect(s.items()[0]).toMatchObject({ result: 'have', bookId: 'd' })
    expect(store.books()).toHaveLength(1)
  })

  it('ontoAShelfNewBooksGoAtItsEndInScanOrder', async () => {
    store.create(book('x', { shelfId: 's1', shelfPosition: 1 }))
    const s = new ScanSession(store, lookup, { shelfId: 's1' })
    await Promise.all([s.scanned(DUNE), s.scanned(EMMA)])
    await s.confirm(DUNE)
    await s.confirm(EMMA)
    const shelf = store.books().filter((b) => b.shelfId === 's1').sort((a, b) => (a.shelfPosition ?? 0) - (b.shelfPosition ?? 0))
    expect(shelf.map((b) => b.title)).toEqual(['Book x', 'Dune', 'Emma'])
    expect(byIsbn(DUNE)?.status).toBe('TO_READ')
  })

  it('ontoAShelfAnEbookStaysAsItIs', async () => {
    store.create(book('d', { isbn: DUNE, title: 'Dune', authors: 'Frank Herbert', medium: 'EBOOK' }))
    store.create(book('w', { isbn: EMMA, title: 'Emma', authors: 'Jane Austen', status: 'WISHLIST', medium: 'EBOOK' }))
    const before = [store.book('d'), store.book('w')]
    const s = new ScanSession(store, lookup, { shelfId: 's1', upload: async () => {} })
    await s.scanned(DUNE)
    await s.scanned(EMMA)
    expect(result(s, DUNE)).toBe('ebook')
    expect(result(s, EMMA)).toBe('ebook')
    const key = await s.addFromCover('Dune', 'Frank Herbert', new Blob(['x']))
    expect(result(s, key)).toBe('ebook')
    s.undo(DUNE)
    expect([store.book('d'), store.book('w')]).toEqual(before)
    expect(result(s, DUNE)).toBe('ebook')
  })

  it('ontoAShelfAnOwnedBookMovesAndUndoPutsItBack', async () => {
    store.create(book('d', { isbn: DUNE, title: 'Dune', status: 'WISHLIST', shelfId: 'other', shelfPosition: 3 }))
    const s = new ScanSession(store, lookup, { shelfId: 's1' })
    await s.scanned(DUNE)
    expect(result(s, DUNE)).toBe('placed')
    // A To buy book in your hands is now yours: it becomes To read.
    expect(store.book('d')).toMatchObject({ shelfId: 's1', status: 'TO_READ' })
    s.undo(DUNE)
    expect(result(s, DUNE)).toBe('undone')
    expect(store.book('d')).toMatchObject({ shelfId: 'other', shelfPosition: 3, status: 'WISHLIST' })
  })

  it('aBookAlreadyOnThisShelfStays', async () => {
    store.create(book('d', { isbn: DUNE, title: 'Dune', shelfId: 's1', shelfPosition: 2 }))
    const s = new ScanSession(store, lookup, { shelfId: 's1' })
    await s.scanned(DUNE)
    expect(result(s, DUNE)).toBe('onShelf')
    expect(store.book('d')?.shelfPosition).toBe(2)
  })

  it('undoRemovesAnAddedBook', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    await s.confirm(DUNE)
    s.undo(DUNE)
    expect(result(s, DUNE)).toBe('undone')
    expect(byIsbn(DUNE)).toBeUndefined()
  })

  it('notFoundAndALookupFailureThatCanBeRetried', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned('9789720047144')
    expect(result(s, '9789720047144')).toBe('notFound')
    await s.scanned(UNKNOWN)
    expect(result(s, UNKNOWN)).toBe('notFound')
    await s.scanned(OFFLINE)
    expect(result(s, OFFLINE)).toBe('failed')
    online = true
    await s.retry(OFFLINE)
    expect(result(s, OFFLINE)).toBe('found')
  })

  it('tellsWhoListensWhenItChanges', async () => {
    const s = new ScanSession(store, lookup)
    const heard = vi.fn()
    const stop = s.subscribe(heard)
    await s.scanned(DUNE)
    expect(heard).toHaveBeenCalled()
    stop()
  })

  it('confirmPutsTheBookOnTheShelfChosenForIt', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(DUNE)
    await s.confirm(DUNE, 'WISHLIST')
    expect(byIsbn(DUNE)?.status).toBe('WISHLIST')
    await s.scanned(EMMA)
    await s.confirm(EMMA, 'WISHLIST')
    expect(byIsbn(EMMA)?.status).toBe('WISHLIST')
  })

  it('aPileAddsEveryNewBookAtOnceAndUndoTakesItOut', async () => {
    const s = new ScanSession(store, lookup)
    s.setPile('READ')
    await s.scanned(DUNE)
    expect(result(s, DUNE)).toBe('added')
    expect(byIsbn(DUNE)).toMatchObject({ status: 'READ', dateRead: null })
    s.undo(DUNE)
    expect(byIsbn(DUNE)).toBeUndefined()
    // Scanned again after Undo, it is added again.
    await s.scanned(DUNE)
    expect(byIsbn(DUNE)?.status).toBe('READ')
  })

  it('aPileLeavesTheBooksOfTheLibraryAsTheyAre', async () => {
    store.create(book('d', { isbn: DUNE, title: 'Dune', status: 'WISHLIST' }))
    const s = new ScanSession(store, lookup)
    s.setPile('READ')
    await s.scanned(DUNE)
    expect(result(s, DUNE)).toBe('have')
    expect(store.books()).toEqual([expect.objectContaining({ id: 'd', status: 'WISHLIST' })])
  })

  it('thePileIsTheOneChosenWhenTheBookWasScanned', async () => {
    let answer: (book: Found) => void = () => {}
    const slow: Lookup = { ...lookup, lookupIsbn: (isbn) => (isbn === EMMA ? new Promise((r) => { answer = r }) : lookup.lookupIsbn(isbn)) }
    const s = new ScanSession(store, slow)
    await s.scanned(DUNE)
    s.setPile('READ')
    // One already waiting for its answer keeps waiting.
    expect(result(s, DUNE)).toBe('found')
    const scan = s.scanned(EMMA)
    s.setPile(null)
    answer(found(EMMA, 'Emma', 'Jane Austen'))
    await scan
    expect(byIsbn(EMMA)?.status).toBe('READ')
    expect(byIsbn(DUNE)).toBeUndefined()
  })

  it('aPileOntoAShelfGoesOnItInScanOrderNeverToBuy', async () => {
    const s = new ScanSession(store, lookup, { shelfId: 's1' })
    s.setPile('WISHLIST')
    await Promise.all([s.scanned(DUNE), s.scanned(EMMA)])
    expect(byIsbn(DUNE)).toMatchObject({ status: 'TO_READ', shelfId: 's1' })
    expect(byIsbn(EMMA)?.shelfPosition ?? 0).toBeGreaterThan(byIsbn(DUNE)?.shelfPosition ?? Infinity)
  })

  it('aBookNotFoundAndAddedByHandKeepsItsRow', async () => {
    const s = new ScanSession(store, lookup)
    await s.scanned(UNKNOWN)
    await s.scanned(EMMA)
    store.create(book('h', { title: 'By hand', isbn: UNKNOWN }))
    s.addedByHand('h', UNKNOWN)
    expect(s.items().map((i) => [i.isbn, i.result])).toEqual([[EMMA, 'found'], [UNKNOWN, 'added']])
    expect(s.items()[1].bookId).toBe('h')
  })

  const photo = new Blob(['jpeg'], { type: 'image/jpeg' })

  it('aBookFromItsCoverGoesToTheShelfChosenForIt', async () => {
    const s = new ScanSession(store, lookup, { upload: async () => {} })
    await s.addFromCover('O Primo Basílio', 'Eça de Queirós', photo, 'WISHLIST')
    expect(store.books().find((b) => b.title === 'O Primo Basílio')?.status).toBe('WISHLIST')
  })

  it('addFromCoverSavesWithThePhotoAsCover', async () => {
    const upload = vi.fn(async (id: string) => store.edit('books', id, { cover_url: 'photo' }))
    const s = new ScanSession(store, lookup, { upload })
    const key = await s.addFromCover('O Primo Basílio', 'Eça de Queirós', photo)
    expect(result(s, key)).toBe('coverAdded')
    const added = store.books().find((b) => b.title === 'O Primo Basílio')
    expect(added).toMatchObject({ authors: 'Eça de Queirós', isbn: null, status: 'TO_READ', coverUrl: 'photo' })
    expect(upload).toHaveBeenCalledWith(added?.id, photo)
    // Undo takes it back out, as for a scanned book.
    s.undo(key)
    expect(result(s, key)).toBe('undone')
    expect(store.books()).toHaveLength(0)
  })

  it('addFromCoverOfABookYouOwnSaysSo', async () => {
    store.create(book('p', { title: 'O primo Basílio: episódio doméstico', authors: 'Eça de Queirós, Outro', status: 'READ' }))
    const upload = vi.fn(async () => {})
    const s = new ScanSession(store, lookup, { upload })
    const key = await s.addFromCover('O Primo Basilio', 'Eça de Queirós', photo)
    expect(result(s, key)).toBe('have')
    expect(store.books()).toHaveLength(1)
    expect(upload).not.toHaveBeenCalled()
  })

  it('addFromCoverOntoAShelfPlacesItAtTheEnd', async () => {
    const s = new ScanSession(store, lookup, { shelfId: 's1', upload: async () => {} })
    await s.scanned(DUNE)
    await s.confirm(DUNE)
    const key = await s.addFromCover('O Primo Basílio', 'Eça de Queirós', photo)
    expect(result(s, key)).toBe('coverAdded')
    const added = store.books().find((b) => b.title === 'O Primo Basílio')
    expect(added?.shelfId).toBe('s1')
    expect(added?.shelfPosition ?? 0).toBeGreaterThan(byIsbn(DUNE)?.shelfPosition ?? Infinity)
  })
})
