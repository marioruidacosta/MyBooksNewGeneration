import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book, SyncRow } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { EbookOptions } from './EbookOptions'
import { useEbookHere, useEbookPruning } from './ebookFiles'
import { openShelf, type EbookShelf } from './shelf'
import { minimalEpub, testEpub, testZip } from './testZip'

function book(id: string): Book {
  return {
    id, isbn: null, title: `Book ${id}`, authors: 'Someone', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false,
  }
}

const phoneEbook: SyncRow = {
  table: 'ebooks', id: 'b1', seq: 1, times: { format: 5 },
  fields: { format: 'EPUB', file_name: 'blindness.epub', size: 1234, deleted: false },
}

async function open(rows: SyncRow[] = [], pullFails = false) {
  const api: SyncApi = {
    pull: async (after) => {
      if (pullFails) throw new Error('offline')
      return after === 0 ? { rows, last: rows.length } : { rows: [], last: after }
    },
    push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
    onPing: () => () => {},
  }
  const store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
  store.create(book('b1'))
  return store
}

const epub = (name = 'Ensaio.epub', bytes: Uint8Array<ArrayBuffer> | string = minimalEpub()) => new File([bytes], name, { type: 'application/epub+zip' })

/** As "Where it is" shows them. */
function Options(props: { store: LibraryStore; bookId: string; installed: boolean; shelf: Promise<EbookShelf | null>; onRead: () => void }) {
  const [here, setHere] = useEbookHere(props.shelf, props.bookId)
  return <EbookOptions {...props} here={here} onHere={setHere} />
}

const NONE = Promise.resolve(null)
let store: LibraryStore
let shelf: EbookShelf
let kept: Promise<EbookShelf>
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  shelf = (await openShelf('u1'))!
  kept = Promise.resolve(shelf)
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store?.close()
})

describe('an ebook’s options', () => {
  it('inTheAppAnEbookIsAddedAndShown', async () => {
    store = await open()
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.upload(await screen.findByLabelText('Add ebook'), epub())
    expect(await screen.findByText('Ensaio.epub · 1 KB')).toBeInTheDocument()
    for (const name of ['Read now', 'Replace', 'Remove']) expect(screen.getByRole('button', { name })).toBeInTheDocument()
    expect(await shelf.info('b1')).toMatchObject({ name: 'Ensaio.epub' })
  })

  it('readOpensTheReader', async () => {
    store = await open()
    await shelf.put('b1', epub())
    const onRead = vi.fn()
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={onRead} />)
    await user.click(await screen.findByRole('button', { name: 'Read now' }))
    expect(onRead).toHaveBeenCalledTimes(1)
  })

  it('removeTakesTheEbookOffThisDevice', async () => {
    store = await open()
    await shelf.put('b1', epub())
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true)
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.click(await screen.findByRole('button', { name: 'Remove' }))
    expect(confirm).toHaveBeenCalledTimes(1)
    expect(await screen.findByRole('button', { name: 'Add ebook' })).toBeInTheDocument()
    expect(await shelf.info('b1')).toBeNull()
  })

  it('removeAsksFirst', async () => {
    store = await open()
    await shelf.put('b1', epub())
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.click(await screen.findByRole('button', { name: 'Remove' }))
    expect(screen.getByRole('button', { name: 'Read now' })).toBeInTheDocument()
    expect(await shelf.info('b1')).not.toBeNull()
  })

  it('aFailedRemoveSaysSo', async () => {
    store = await open()
    await shelf.put('b1', epub())
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    vi.spyOn(shelf, 'remove').mockRejectedValue(new Error('no room'))
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.click(await screen.findByRole('button', { name: 'Remove' }))
    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't remove the ebook. Try again.")
    expect(screen.getByRole('button', { name: 'Read now' })).toBeInTheDocument()
  })

  it('aBrokenFileIsRefusedAndNothingIsKept', async () => {
    store = await open()
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.upload(await screen.findByLabelText('Add ebook'), epub('fake.epub', '%PDF-1.7 not a zip'))
    expect(await screen.findByRole('alert')).toHaveTextContent("That file isn't an EPUB.")
    expect(await shelf.all()).toEqual([])
  })

  it('aProtectedFileIsNotKept', async () => {
    store = await open()
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.upload(await screen.findByLabelText('Add ebook'), epub('adobe.epub', testEpub('<package/>', [['META-INF/rights.xml', '<rights/>']])))
    expect(await screen.findByRole('alert')).toHaveTextContent('This book is protected with Adobe DRM. Read it in Adobe Digital Editions.')
    await user.upload(screen.getByLabelText('Add ebook'), epub('other.epub', testEpub('<package/>', [['META-INF/encryption.xml', '<x Algorithm="http://other"/>']])))
    expect(await screen.findByText("This file is protected and can't be opened.")).toBeInTheDocument()
    expect(await shelf.all()).toEqual([])
    expect(store.book('b1')?.medium).toBeNull()
  })

  it('aZipThatIsNotAnEpubIsRefused', async () => {
    store = await open()
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    // A .docx, a comic or a truncated download: a zip, but no EPUB inside.
    await user.upload(await screen.findByLabelText('Add ebook'), epub('fake.epub', testZip([['word/document.xml', '<w/>']])))
    expect(await screen.findByRole('alert')).toHaveTextContent("That file isn't an EPUB.")
    await user.upload(screen.getByLabelText('Add ebook'), epub('cut.epub', minimalEpub().slice(0, 40)))
    expect(await screen.findByRole('alert')).toHaveTextContent("That file isn't an EPUB.")
    expect(await shelf.all()).toEqual([])
  })

  it('inTheAppThePhonesEbookIsAHint', async () => {
    store = await open([phoneEbook])
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    expect(await screen.findByText(/On a phone: blindness\.epub/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add ebook' })).toBeInTheDocument()
  })

  it('inABrowserReadIsDisabledWithAHint', async () => {
    store = await open([phoneEbook])
    render(<Options store={store} bookId="b1" installed={false} shelf={NONE} onRead={vi.fn()} />)
    expect(screen.getByText(/On a phone: blindness\.epub/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Read now' })).toBeDisabled()
    expect(screen.getByText('Read it in the Libravio app on your phone')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add ebook' })).not.toBeInTheDocument()
  })

  it('inABrowserWithoutAPhoneEbookThereIsNoSection', async () => {
    store = await open()
    render(<Options store={store} bookId="b1" installed={false} shelf={NONE} onRead={vi.fn()} />)
    expect(screen.queryByRole('region', { name: 'Ebook' })).not.toBeInTheDocument()
  })

  it('aDeletedBookLosesItsEbook', async () => {
    store = await open()
    await shelf.put('b1', epub())
    function Harness() {
      useEbookPruning(store, Promise.resolve(shelf))
      return null
    }
    render(<Harness />)
    act(() => store.remove('books', 'b1'))
    await waitFor(async () => expect(await shelf.info('b1')).toBeNull())
  })

  function prune() {
    function Harness() {
      useEbookPruning(store, Promise.resolve(shelf))
      return null
    }
    render(<Harness />)
  }
  const settled = () => act(async () => new Promise((r) => setTimeout(r, 50)))

  it('choosingPaperRemovesTheFile', async () => {
    store = await open()
    await shelf.put('b1', epub())
    await shelf.setPlace('b1', { cfi: 'c', fraction: 0.5 })
    await shelf.addBookmark({ id: 'm', bookId: 'b1', cfi: 'c', label: 'x', at: 1 })
    await shelf.addHighlight('b1', 'q1', 'c')
    store.edit('books', 'b1', { medium: 'EBOOK' })
    prune()
    await settled()
    expect(await shelf.info('b1')).not.toBeNull()
    act(() => store.edit('books', 'b1', { medium: 'PAPER' }))
    await waitFor(async () => expect(await shelf.info('b1')).toBeNull())
    expect(await shelf.place('b1')).toBeNull()
    expect(await shelf.bookmarks('b1')).toEqual([])
    expect(await shelf.highlights('b1')).toEqual([])
  })

  it('aFileAlreadyHereMakesItsBookAnEbook', async () => {
    store = await open()
    store.create({ ...book('b1'), id: 'b2' })
    store.create({ ...book('b1'), id: 'b3', medium: 'PAPER' })
    await shelf.put('b1', epub())
    await shelf.put('b3', epub())
    prune()
    await waitFor(() => expect(store.book('b1')?.medium).toBe('EBOOK'))
    await settled()
    // Never chosen, and it keeps its file.
    expect(await shelf.info('b1')).not.toBeNull()
    expect(store.book('b2')?.medium).toBeNull()
    // Paper was chosen: the file goes, the choice stays.
    expect(store.book('b3')?.medium).toBe('PAPER')
    expect(await shelf.info('b3')).toBeNull()
  })

  it('nothingIsRemovedOrChosenBeforeTheLibraryHasLoaded', async () => {
    store = await open([], true)
    store.create({ ...book('b1'), id: 'b2', medium: 'PAPER' })
    await shelf.put('b1', epub())
    await shelf.put('b2', epub())
    prune()
    await settled()
    expect(await shelf.info('b2')).not.toBeNull()
    expect(store.book('b1')?.medium).toBeNull()
  })

  it('aChangeThatLeavesTheBooksAloneDoesNotListThemAgain', async () => {
    // Sync status and other changes come often; only a new list of books is worth reading through.
    store = await open()
    let reads = 0
    const listed = book('b1')
    Object.defineProperty(listed, 'id', {
      get: () => {
        reads++
        return 'b1'
      },
    })
    vi.spyOn(store, 'books').mockReturnValue([listed])
    let changed = () => {}
    vi.spyOn(store, 'subscribe').mockImplementation((fn: () => void) => {
      changed = fn
      return () => {}
    })
    function Harness() {
      useEbookPruning(store, Promise.resolve(shelf))
      return null
    }
    render(<Harness />)
    expect(reads).toBeGreaterThan(0)
    const first = reads
    act(() => changed())
    act(() => changed())
    expect(reads).toBe(first)
  })

  it('nothingIsPrunedBeforeTheLibraryHasLoaded', async () => {
    // No books because the library couldn't be fetched, not because they were deleted.
    store = await open([], true)
    store.remove('books', 'b1')
    store.create({ ...book('b1'), id: 'b2' })
    await shelf.put('b1', epub())
    function Harness() {
      useEbookPruning(store, Promise.resolve(shelf))
      return null
    }
    render(<Harness />)
    await new Promise((r) => setTimeout(r, 50))
    expect(await shelf.info('b1')).not.toBeNull()
  })

  it('theFirstEbookAsksToKeepTheStorage', async () => {
    store = await open()
    const persist = vi.fn(async () => true)
    Object.defineProperty(navigator, 'storage', { value: { persist }, configurable: true })
    const user = userEvent.setup()
    render(<Options store={store} bookId="b1" installed shelf={kept} onRead={vi.fn()} />)
    await user.upload(await screen.findByLabelText('Add ebook'), epub())
    await screen.findByText('Ensaio.epub · 1 KB')
    expect(persist).toHaveBeenCalledTimes(1)
  })
})
