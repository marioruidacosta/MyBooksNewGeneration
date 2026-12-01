import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ReaderPage } from './ReaderPage'
import { openShelf, type EbookShelf } from './shelf'
import type { EbookView, Relocation } from './view'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

function book(over: Partial<Book> = {}): Book {
  return {
    id: 'b1', isbn: null, title: 'Ensaio', authors: 'Saramago', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

/** A view that records what the reader asks of it, and lets a test move it. */
function fakeView(over: Partial<EbookView> = {}) {
  let relocate: (r: Relocation) => void = () => {}
  let select: (s: { text: string; cfi: string } | null) => void = () => {}
  let tapMark: (cfi: string) => void = () => {}
  let tap: (x: number) => void = () => {}
  const view = {
    open: vi.fn(async () => {}),
    next: vi.fn(async () => {}),
    prev: vi.fn(async () => {}),
    goTo: vi.fn(async () => {}),
    toc: () => [
      { label: 'Capítulo I', href: 'c1.xhtml' },
      { label: 'Capítulo II', href: 'c2.xhtml' },
    ],
    setLook: vi.fn(),
    onRelocate: (fn: (r: Relocation) => void) => void (relocate = fn),
    onSelect: (fn: (s: { text: string; cfi: string } | null) => void) => void (select = fn),
    onTapMark: (fn: (cfi: string) => void) => void (tapMark = fn),
    onTap: (fn: (x: number) => void) => void (tap = fn),
    mark: vi.fn(async () => {}),
    unmark: vi.fn(async () => {}),
    close: vi.fn(),
    ...over,
  } satisfies EbookView
  return {
    view,
    relocate: (r: Relocation) => act(() => relocate(r)),
    select: (s: { text: string; cfi: string } | null) => act(() => select(s)),
    tapMark: (cfi: string) => act(() => tapMark(cfi)),
    tap: (x: number) => act(() => tap(x)),
  }
}

let store: LibraryStore
let shelf: EbookShelf
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  localStorage.clear()
  shelf = (await openShelf('u1'))!
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
  store.create(book())
  await shelf.put('b1', new File(['PK epub'], 'Ensaio.epub', { type: 'application/epub+zip' }))
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const show = (f: ReturnType<typeof fakeView>, onClose = vi.fn()) =>
  render(<ReaderPage store={store} bookId="b1" shelf={Promise.resolve(shelf)} makeView={async () => f.view} onClose={onClose} />)

describe('reading an ebook', () => {
  it('opensWhereItWasLastClosed', async () => {
    await shelf.setPlace('b1', { cfi: 'epubcfi(/6/4)', fraction: 0.3 })
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    expect(vi.mocked(f.view.open).mock.calls[0][1]).toBe('epubcfi(/6/4)')
    expect((vi.mocked(f.view.open).mock.calls[0][0] as File).name).toBe('Ensaio.epub')
  })

  it('aFirstOpenStartsAtTheBeginning', async () => {
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    expect(vi.mocked(f.view.open).mock.calls[0][1]).toBeNull()
  })

  it('tappingTheEdgesTurnsPages', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await user.click(await screen.findByRole('button', { name: 'Next page' }))
    await user.click(screen.getByRole('button', { name: 'Previous page' }))
    expect(f.view.next).toHaveBeenCalledTimes(1)
    expect(f.view.prev).toHaveBeenCalledTimes(1)
  })

  it('whereYouAreIsShownAndKept', async () => {
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'c42', fraction: 0.42, chapter: 'II' })
    expect(await screen.findByText('II · 42%')).toBeInTheDocument()
    await waitFor(async () => expect(await shelf.place('b1')).toEqual({ cfi: 'c42', fraction: 0.42 }))
  })

  it('progressIsWrittenOnlyWhenTheWholePercentChanges', async () => {
    const f = fakeView()
    const edit = vi.spyOn(store, 'edit')
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'start', fraction: 0.4, chapter: null })
    f.relocate({ cfi: 'a', fraction: 0.421, chapter: null })
    f.relocate({ cfi: 'b', fraction: 0.424, chapter: null })
    f.relocate({ cfi: 'c', fraction: 0.43, chapter: null })
    const progress = edit.mock.calls.filter(([table]) => table === 'books').map(([, , fields]) => fields)
    expect(progress).toEqual([{ progress_percent: 42 }, { progress_percent: 43 }])
  })

  it('openingTheReaderDoesNotChangeTheProgress', async () => {
    // The Samsung has it at 60%: opening here (at the start) must not set it to 1% before a page is turned.
    store.edit('books', 'b1', { progress_percent: 60 })
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'start', fraction: 0.01, chapter: null })
    expect(store.book('b1')?.progressPercent).toBe(60)
    f.relocate({ cfi: 'next', fraction: 0.02, chapter: null })
    expect(store.book('b1')?.progressPercent).toBe(2)
  })

  it('tapsTurnPagesAndShowOrHideTheControls', async () => {
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.tap(0.1)
    f.tap(0.9)
    expect(f.view.prev).toHaveBeenCalledTimes(1)
    expect(f.view.next).toHaveBeenCalledTimes(1)
    f.tap(0.5)
    expect(screen.queryByRole('button', { name: 'Close' })).not.toBeInTheDocument()
    f.tap(0.5)
    expect(screen.getByRole('button', { name: 'Close' })).toBeInTheDocument()
  })

  it('aPlaceWithoutAPositionWritesNothing', async () => {
    // A blank page (one the cleaner emptied) has no position: foliate reports NaN.
    const f = fakeView()
    const edit = vi.spyOn(store, 'edit')
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'start', fraction: 0.1, chapter: 'I' })
    f.relocate({ cfi: 'blank', fraction: Number.NaN, chapter: null })
    expect(screen.queryByText(/NaN/)).not.toBeInTheDocument()
    expect(edit.mock.calls.filter(([table]) => table === 'books')).toEqual([])
  })

  it('openingDoesNotChangeTheStatus', async () => {
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'a', fraction: 0.1, chapter: null })
    expect(store.book('b1')?.status).toBe('TO_READ')
  })

  it('contentsGoesToAChapter', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await user.click(await screen.findByRole('button', { name: 'Contents' }))
    await user.click(screen.getByRole('button', { name: 'Capítulo II' }))
    expect(f.view.goTo).toHaveBeenCalledWith('c2.xhtml')
    expect(screen.queryByRole('button', { name: 'Capítulo II' })).not.toBeInTheDocument()
  })

  it('textSizeAndPageColoursApply', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await waitFor(() => expect(f.view.setLook).toHaveBeenCalledWith({ size: 100, colors: 'light' }))
    // Size and colours are behind one short button, so the bar fits a phone.
    expect(screen.queryByRole('button', { name: 'A+' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Text and page' }))
    await user.click(screen.getByRole('button', { name: 'A+' }))
    expect(f.view.setLook).toHaveBeenLastCalledWith({ size: 110, colors: 'light' })
    await user.click(screen.getByRole('button', { name: 'Sepia' }))
    expect(f.view.setLook).toHaveBeenLastCalledWith({ size: 110, colors: 'sepia' })
    // Kept on this device for the next book.
    expect(JSON.parse(localStorage.getItem('mybooks.reader.look') ?? '{}')).toEqual({ size: 110, colors: 'sepia' })
  })

  it('aBookThatWontOpenSaysSo', async () => {
    const f = fakeView({ open: vi.fn(async () => Promise.reject(new Error('bad zip'))) })
    const onClose = vi.fn()
    const user = userEvent.setup()
    show(f, onClose)
    expect(await screen.findByText("This ebook can't be opened")).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Close' }))
    expect(onClose).toHaveBeenCalled()
  })

  it('aMissingFileSaysSo', async () => {
    await shelf.remove('b1')
    const f = fakeView()
    show(f)
    expect(await screen.findByText("This ebook isn't on this device any more")).toBeInTheDocument()
    expect(f.view.open).not.toHaveBeenCalled()
  })

  it('closingLetsTheViewGo', async () => {
    const f = fakeView()
    const { unmount } = show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    unmount()
    expect(f.view.close).toHaveBeenCalled()
  })

  it('aBookmarkIsAddedListedAndGoneTo', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'c1', fraction: 0.5, chapter: 'II' })
    await user.click(screen.getByRole('button', { name: 'Bookmarks' }))
    await user.click(screen.getByRole('button', { name: 'Add bookmark here' }))
    const list = await screen.findByRole('list', { name: 'Bookmarks' })
    await user.click(within(list).getByRole('button', { name: 'II · 50%' }))
    expect(f.view.goTo).toHaveBeenCalledWith('c1')
    await user.click(screen.getByRole('button', { name: 'Bookmarks' }))
    await user.click(screen.getByRole('button', { name: 'Delete bookmark II · 50%' }))
    await waitFor(async () => expect(await shelf.bookmarks('b1')).toEqual([]))
    expect(screen.queryByRole('button', { name: 'II · 50%' })).not.toBeInTheDocument()
  })

  it('aHighlightBecomesAQuote', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.select({ text: '  a memória é um espelho  ', cfi: 'h1' })
    await user.click(screen.getByRole('button', { name: 'Highlight' }))
    expect(store.quotes('b1')).toMatchObject([{ text: 'a memória é um espelho', page: null, position: null }])
    await waitFor(async () => expect(await shelf.highlights('b1')).toEqual([{ quoteId: store.quotes('b1')[0].id, cfi: 'h1' }]))
    expect(f.view.mark).toHaveBeenCalledWith('h1')
    expect(screen.queryByRole('button', { name: 'Highlight' })).not.toBeInTheDocument()
  })

  it('highlightsAreShownWhenTheBookIsReopened', async () => {
    store.createQuote({ id: 'q1', bookId: 'b1', text: 'x', page: null, dateAdded: 1, position: null, deleted: false })
    await shelf.addHighlight('b1', 'q1', 'h1')
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.mark).toHaveBeenCalledWith('h1'))
  })

  it('aLongSelectionIsCutToTheQuoteLimit', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.select({ text: 'a'.repeat(6000), cfi: 'h1' })
    await user.click(screen.getByRole('button', { name: 'Highlight' }))
    expect(store.quotes('b1')[0].text).toHaveLength(5000)
  })

  it('aBookThatBecomesPaperClosesItsReaderAndKeepsNothing', async () => {
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.relocate({ cfi: 'a', fraction: 0.1, chapter: null })
    await waitFor(async () => expect(await shelf.place('b1')).not.toBeNull())
    // Chosen on another device, synced here; the pruning lets go of everything.
    act(() => store.edit('books', 'b1', { medium: 'PAPER' }))
    await shelf.remove('b1')
    expect(await screen.findByRole('alert')).toHaveTextContent("This ebook isn't on this device any more")
    expect(f.view.close).toHaveBeenCalled()
    f.relocate({ cfi: 'b', fraction: 0.5, chapter: null })
    await new Promise((r) => setTimeout(r, 30))
    expect(await shelf.place('b1')).toBeNull()
    expect(store.book('b1')?.progressPercent).not.toBe(50)
    expect(screen.queryByRole('button', { name: 'Bookmarks' })).not.toBeInTheDocument()
  })

  it('onlySpacesCannotBeHighlighted', async () => {
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    f.select({ text: '  \n\t ', cfi: 'h1' })
    expect(screen.queryByRole('button', { name: 'Highlight' })).not.toBeInTheDocument()
  })

  it('theCutNeverSplitsACharacter', async () => {
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    // The emoji is two UTF-16 units across the limit: it goes whole, never half.
    f.select({ text: `${'a'.repeat(4999)}😀b`, cfi: 'h1' })
    await user.click(screen.getByRole('button', { name: 'Highlight' }))
    expect(store.quotes('b1')[0].text).toBe('a'.repeat(4999))
  })

  it('aContentsListWithTheSameLinkTwiceShowsBoth', async () => {
    const error = vi.spyOn(console, 'error')
    const f = fakeView({ toc: () => [{ label: 'Parte I', href: 'c1.xhtml' }, { label: 'Capítulo 1', href: 'c1.xhtml' }] })
    const user = userEvent.setup()
    show(f)
    await user.click(await screen.findByRole('button', { name: 'Contents' }))
    expect(screen.getByRole('button', { name: 'Parte I' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Capítulo 1' })).toBeInTheDocument()
    expect(error.mock.calls.flat().join(' ')).not.toMatch(/same key/)
  })

  it('aHighlightWhoseQuoteIsGoneIsNotShown', async () => {
    await shelf.addHighlight('b1', 'gone', 'h9')
    const f = fakeView()
    show(f)
    await waitFor(() => expect(f.view.open).toHaveBeenCalled())
    await waitFor(async () => expect(await shelf.highlights('b1')).toEqual([]))
    expect(f.view.mark).not.toHaveBeenCalledWith('h9')
  })

  it('removingAHighlightKeepsTheQuote', async () => {
    store.createQuote({ id: 'q1', bookId: 'b1', text: 'x', page: null, dateAdded: 1, position: null, deleted: false })
    await shelf.addHighlight('b1', 'q1', 'h1')
    const f = fakeView()
    const user = userEvent.setup()
    show(f)
    await waitFor(() => expect(f.view.mark).toHaveBeenCalledWith('h1'))
    f.tapMark('h1')
    await user.click(screen.getByRole('button', { name: 'Remove highlight' }))
    expect(f.view.unmark).toHaveBeenCalledWith('h1')
    await waitFor(async () => expect(await shelf.highlights('b1')).toEqual([]))
    expect(store.quotes('b1')).toHaveLength(1)
  })
})
