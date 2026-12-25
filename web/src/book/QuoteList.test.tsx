import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import { LibraryStore } from '../sync/store'
import type { PageWord } from '../quotes/pageText'
import type { PageReader } from '../quotes/pageReader'
import { ToastProvider } from '../ui/Toast'
import { QuoteList } from './QuoteList'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

const word = (text: string, line: number, col: number): PageWord => ({
  text,
  box: { x0: col * 50, y0: line * 30, x1: col * 50 + 40, y1: line * 30 + 20 },
  line,
  paragraph: 0,
})
const page = [word('o', 0, 0), word('rei', 0, 1), word('construc-', 0, 2), word('tion', 1, 0)]
const size = { width: 200, height: 100 }
const photo = new File(['jpeg'], 'page.jpg', { type: 'image/jpeg' })

const readerOf = (read: PageReader['read']) => async (): Promise<PageReader> => ({ read, close: async () => {} })

let store: LibraryStore
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  URL.createObjectURL = vi.fn(() => 'blob:photo')
  URL.revokeObjectURL = vi.fn()
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const newQuote = () => screen.getByRole('textbox', { name: 'New quote' })
const quotePage = () => screen.getByRole('spinbutton', { name: 'Quote page' })

describe('a quote from a photo', () => {
  it('aPhotoBecomesTheNewQuoteWithThePage', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" currentPage={42} pageReader={readerOf(async () => ({ words: page, size }))} />)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    await user.click(await screen.findByRole('button', { name: 'rei' }))
    await user.click(screen.getByRole('button', { name: 'tion' }))
    await user.click(screen.getByRole('button', { name: 'Use this' }))
    expect(newQuote()).toHaveValue('rei construction')
    expect(quotePage()).toHaveValue(42)
    expect(screen.queryByRole('button', { name: 'Use this' })).not.toBeInTheDocument()
    // Nothing is saved until Add quote.
    expect(store.quotes('b1')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(store.quotes('b1')).toMatchObject([{ text: 'rei construction', page: 42 }])
  })

  it('wholePageFillsTheBoxToo', async () => {
    const user = userEvent.setup()
    const long = Array.from({ length: 1200 }, (_, i) => word('palavra', i, 0))
    render(<QuoteList store={store} bookId="b1" pageReader={readerOf(async () => ({ words: long, size: { width: 200, height: 40_000 } }))} />)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    await user.click(await screen.findByRole('button', { name: 'Whole page' }))
    expect((newQuote() as HTMLTextAreaElement).value).toHaveLength(5000)
    expect(quotePage()).toHaveValue(null)
    // 1,200 boxes take about 4 s on their own; the whole suite at once makes it slower.
  }, 15_000)

  it('aPhotoWithNoTextSaysSo', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" pageReader={readerOf(async () => ({ words: [], size }))} />)
    await user.type(newQuote(), 'draft')
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByText('No text found in the photo')).toBeInTheDocument()
    expect(newQuote()).toHaveValue('draft')
    // The button and its message share a row of their own under the form.
    const row = screen.getByText('No text found in the photo').closest('.quote__photo')
    expect(row).not.toBeNull()
    expect(row).toContainElement(screen.getByRole('button', { name: 'From a photo' }))
  })

  it('aFailingReaderSaysWhatToDo', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" pageReader={readerOf(async () => Promise.reject(new Error('offline')))} />)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByText("Couldn't read the page. Check your connection and try again, or type the quote.")).toBeInTheDocument()
  })

  it('retakeOpensTheCameraAgainAndKeepsThePhotoUntilANewOne', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" pageReader={readerOf(async () => ({ words: page, size }))} />)
    await user.type(newQuote(), 'draft')
    await user.upload(screen.getByLabelText('From a photo'), photo)
    const click = vi.spyOn(HTMLInputElement.prototype, 'click')
    await user.click(await screen.findByRole('button', { name: 'Retake' }))
    expect(click).toHaveBeenCalled()
    // Cancelling the camera keeps the photo there was; the form is untouched.
    expect(screen.getByRole('button', { name: 'Use this' })).toBeInTheDocument()
    expect(newQuote()).toHaveValue('draft')
  })

  it('aFailedReadKeepsTheReader', async () => {
    const user = userEvent.setup()
    let tries = 0
    const read: PageReader['read'] = async () => {
      if (tries++ === 0) throw new Error('not a picture')
      return { words: page, size }
    }
    const pageReader = vi.fn(readerOf(read))
    render(<QuoteList store={store} bookId="b1" pageReader={pageReader} />)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByText("Couldn't read the page. Check your connection and try again, or type the quote.")).toBeInTheDocument()
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByRole('button', { name: 'Use this' })).toBeInTheDocument()
    // One reader (and its memory) for both photos: a failed read doesn't start another.
    expect(pageReader).toHaveBeenCalledTimes(1)
  })

  it('theInputAsksForTheCamera', () => {
    render(<QuoteList store={store} bookId="b1" />)
    const input = screen.getByLabelText('From a photo')
    expect(input).toHaveAttribute('accept', 'image/*')
    expect(input).toHaveAttribute('capture', 'environment')
  })

  it('aDeletedQuoteComesBackWithUndo', async () => {
    const user = userEvent.setup({ delay: null })
    store.createQuote({ id: 'q1', bookId: 'b1', text: 'First', page: 3, dateAdded: 1, position: null, deleted: false })
    store.createQuote({ id: 'q2', bookId: 'b1', text: 'Second', page: null, dateAdded: 2, position: null, deleted: false })
    const before = store.quotes('b1')
    render(<ToastProvider><QuoteList store={store} bookId="b1" /></ToastProvider>)
    await user.click(screen.getByRole('button', { name: 'Delete quote 1' }))
    expect(store.quotes('b1').map((q) => q.id)).toEqual(['q2'])
    expect(screen.getByText('Quote deleted')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.quotes('b1')).toEqual(before)
  })
})
