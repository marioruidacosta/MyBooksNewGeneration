import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { blobBytes } from '../io/blobBytes'
import { openShelf, type EbookShelf } from './shelf'

const epub = (name: string, text = 'PK epub bytes') => new File([text], name, { type: 'application/epub+zip' })

let shelf: EbookShelf
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  shelf = (await openShelf('u1'))!
})
afterEach(() => vi.restoreAllMocks())

describe('the ebooks kept on this device', () => {
  it('anEbookIsKeptAndReadBack', async () => {
    await shelf.put('b1', epub('Ensaio.epub'))
    expect(await shelf.info('b1')).toMatchObject({ bookId: 'b1', name: 'Ensaio.epub', size: 13 })
    const file = await shelf.file('b1')
    expect(file?.name).toBe('Ensaio.epub')
    expect(new TextDecoder().decode(await blobBytes(file!))).toBe('PK epub bytes')
  })

  it('keepingAFileDoesNotCopyItsBytesAgain', async () => {
    // A large ebook is read into memory once; storing it must not make a second copy of the bytes.
    const slice = vi.spyOn(ArrayBuffer.prototype, 'slice')
    await blobBytes(epub('Ensaio.epub'))
    const reading = slice.mock.calls.length
    slice.mockClear()
    await shelf.put('b1', epub('Ensaio.epub'))
    expect(slice.mock.calls.length).toBe(reading)
    expect(await shelf.info('b1')).toMatchObject({ size: 13 })
  })

  it('pruneAsksAgainJustBeforeEachRemoval', async () => {
    for (const id of ['b1', 'b2']) await shelf.put(id, epub(`${id}.epub`))
    const live = new Set<string>()
    const real = shelf.remove.bind(shelf)
    vi.spyOn(shelf, 'remove').mockImplementation(async (id) => {
      // While the first goes, the second becomes an ebook again.
      live.add('b2')
      await real(id)
    })
    await shelf.prune((id) => live.has(id))
    expect(await shelf.ids()).toEqual(['b2'])
  })

  it('idsAreTheBooksWithAFile', async () => {
    await shelf.put('b2', epub('b.epub'))
    await shelf.put('b1', epub('a.epub'))
    await shelf.setPlace('b3', { cfi: 'c', fraction: 0 })
    expect((await shelf.ids()).sort()).toEqual(['b1', 'b2'])
  })

  it('aFirstFileStartsAfresh', async () => {
    // Left by a reader still open when an earlier file went.
    await shelf.setPlace('b1', { cfi: 'old', fraction: 0.5 })
    await shelf.addBookmark({ id: 'm', bookId: 'b1', cfi: 'old', label: 'x', at: 1 })
    await shelf.addHighlight('b1', 'q1', 'old')
    await shelf.put('b1', epub('New.epub'))
    expect(await shelf.place('b1')).toBeNull()
    expect(await shelf.bookmarks('b1')).toEqual([])
    expect(await shelf.highlights('b1')).toEqual([])
    // Another file for the same book keeps them, as before.
    await shelf.setPlace('b1', { cfi: 'here', fraction: 0.2 })
    await shelf.put('b1', epub('Newer.epub'))
    expect(await shelf.place('b1')).not.toBeNull()
  })

  it('replacingKeepsOneFile', async () => {
    await shelf.put('b1', epub('Old.epub'))
    await shelf.put('b1', epub('New.epub'))
    expect((await shelf.all()).map((e) => e.name)).toEqual(['New.epub'])
  })

  it('removeLetsGoOfEverythingAboutTheBook', async () => {
    for (const id of ['b1', 'b2']) {
      await shelf.put(id, epub(`${id}.epub`))
      await shelf.setPlace(id, { cfi: `c-${id}`, fraction: 0.5 })
      await shelf.addBookmark({ id: `m-${id}`, bookId: id, cfi: `c-${id}`, label: 'II · 50%', at: 1 })
      await shelf.addHighlight(id, `q-${id}`, `h-${id}`)
    }
    await shelf.remove('b1')
    expect(await shelf.info('b1')).toBeNull()
    expect(await shelf.file('b1')).toBeNull()
    expect(await shelf.place('b1')).toBeNull()
    expect(await shelf.bookmarks('b1')).toEqual([])
    expect(await shelf.highlights('b1')).toEqual([])
    expect(await shelf.info('b2')).not.toBeNull()
    expect(await shelf.bookmarks('b2')).toHaveLength(1)
    expect(await shelf.highlights('b2')).toEqual([{ quoteId: 'q-b2', cfi: 'h-b2' }])
  })

  it('placesAndBookmarksAreKeptPerBook', async () => {
    await shelf.setPlace('b1', { cfi: 'c1', fraction: 0.25 })
    await shelf.addBookmark({ id: 'm2', bookId: 'b1', cfi: 'c2', label: 'later', at: 2 })
    await shelf.addBookmark({ id: 'm1', bookId: 'b1', cfi: 'c1', label: 'earlier', at: 1 })
    await shelf.addBookmark({ id: 'm3', bookId: 'b2', cfi: 'c3', label: 'other', at: 3 })
    expect(await shelf.place('b1')).toEqual({ cfi: 'c1', fraction: 0.25 })
    expect((await shelf.bookmarks('b1')).map((b) => b.label)).toEqual(['earlier', 'later'])
    await shelf.removeBookmark('m1')
    expect((await shelf.bookmarks('b1')).map((b) => b.id)).toEqual(['m2'])
  })

  it('pruneLetsGoOfBooksThatAreGone', async () => {
    await shelf.put('b1', epub('a.epub'))
    await shelf.put('b2', epub('b.epub'))
    await shelf.prune((id) => id === 'b2')
    expect(await shelf.info('b1')).toBeNull()
    expect(await shelf.info('b2')).not.toBeNull()
  })

  it('aFailedSaveLeavesNoRecord', async () => {
    vi.spyOn(FileReader.prototype, 'readAsArrayBuffer').mockImplementation(function (this: FileReader) {
      this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>)
    })
    await expect(shelf.put('b1', epub('a.epub'))).rejects.toThrow()
    expect(await shelf.info('b1')).toBeNull()
  })

  it('eachAccountHasItsOwnShelf', async () => {
    await shelf.put('b1', epub('a.epub'))
    const other = (await openShelf('u2'))!
    expect(await other.info('b1')).toBeNull()
  })
})
