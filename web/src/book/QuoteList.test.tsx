import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { fireEvent, render, screen, within } from '@testing-library/react'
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
const quotePage = () => screen.getByRole('textbox', { name: 'Quote page' })
const add = (user: { click: (el: Element) => Promise<void> }) => user.click(screen.getByRole('button', { name: 'Add a quote' }))

describe('the quotes of a book', () => {
  const two = () => {
    store.createQuote({ id: 'q1', bookId: 'b1', text: 'It is raining', page: 12, dateAdded: 1, position: null, deleted: false })
    store.createQuote({ id: 'q2', bookId: 'b1', text: 'Second', page: null, dateAdded: 2, position: null, deleted: false })
  }

  it('areThereToRead', () => {
    two()
    render(<QuoteList store={store} bookId="b1" />)
    expect(screen.getAllByRole('listitem').map((q) => q.textContent)).toEqual(['It is rainingPage 12Edit', 'SecondEdit'])
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })

  it('oneIsAddedAndAnotherAfterIt', async () => {
    const user = userEvent.setup({ delay: null })
    render(<QuoteList store={store} bookId="b1" />)
    await add(user)
    expect(newQuote()).toHaveFocus()
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Write the quote first.')
    await user.type(newQuote(), 'It is raining')
    await user.type(quotePage(), '1.5')
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(screen.getByRole('alert')).toHaveTextContent('The page must be a whole number.')
    await user.clear(quotePage())
    await user.type(quotePage(), '-3')
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(screen.getByRole('alert')).toHaveTextContent('The page must be 0 or more.')
    expect(store.quotes('b1')).toHaveLength(0)
    await user.clear(quotePage())
    await user.type(quotePage(), '12')
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(store.quotes('b1')).toMatchObject([{ bookId: 'b1', text: 'It is raining', page: 12 }])
    // The form goes, and the way to add another is back, with the focus.
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add a quote' })).toHaveFocus()
  })

  it('oneIsChangedOnlyWithSave', async () => {
    two()
    const user = userEvent.setup({ delay: null })
    const edit = vi.spyOn(store, 'edit')
    render(<QuoteList store={store} bookId="b1" />)
    await user.click(screen.getByRole('button', { name: 'Edit quote 1' }))
    const form = within(screen.getAllByRole('listitem')[0])
    expect(form.getByRole('textbox', { name: 'Quote' })).toHaveValue('It is raining')
    expect(form.getByRole('textbox', { name: 'Quote page' })).toHaveValue('12')
    await user.type(form.getByRole('textbox', { name: 'Quote' }), ' hard')
    await user.click(form.getByRole('button', { name: 'Cancel' }))
    expect(edit).not.toHaveBeenCalled()
    expect(screen.getByText('It is raining')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Edit quote 1' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(edit).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Edit quote 1' }))
    await user.type(screen.getByRole('textbox', { name: 'Quote' }), ' hard')
    await user.clear(screen.getByRole('textbox', { name: 'Quote page' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(store.quotes('b1')[0]).toMatchObject({ text: 'It is raining hard', page: null })
    expect(screen.getByRole('button', { name: 'Edit quote 1' })).toHaveFocus()
  })

  it('oneOverTheLimitOrEmptyIsNotSaved', async () => {
    two()
    const user = userEvent.setup({ delay: null })
    const edit = vi.spyOn(store, 'edit')
    render(<QuoteList store={store} bookId="b1" />)
    await user.click(screen.getByRole('button', { name: 'Edit quote 2' }))
    const box = screen.getByRole('textbox', { name: 'Quote' })
    expect(box).toHaveAttribute('maxlength', '5000')
    fireEvent.change(box, { target: { value: 'x'.repeat(5001) } })
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Quote is too long (5000 characters at most)')
    fireEvent.change(box, { target: { value: ' ' } })
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Write the quote first.')
    expect(edit).not.toHaveBeenCalled()
  })
})

describe('a quote from a photo', () => {
  it('aPhotoBecomesTheNewQuoteWithThePage', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" currentPage={42} pageReader={readerOf(async () => ({ words: page, size }))} />)
    await add(user)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    await user.click(await screen.findByRole('button', { name: 'rei' }))
    await user.click(screen.getByRole('button', { name: 'tion' }))
    await user.click(screen.getByRole('button', { name: 'Use this' }))
    expect(newQuote()).toHaveValue('rei construction')
    expect(quotePage()).toHaveValue('42')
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
    await add(user)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    await user.click(await screen.findByRole('button', { name: 'Whole page' }))
    expect((newQuote() as HTMLTextAreaElement).value).toHaveLength(5000)
    expect(quotePage()).toHaveValue('')
    // 1,200 boxes take about 4 s on their own; the whole suite at once makes it slower.
  }, 15_000)

  it('aPhotoWithNoTextSaysSo', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" pageReader={readerOf(async () => ({ words: [], size }))} />)
    await add(user)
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
    await add(user)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByText("Couldn't read the page. Check your connection and try again, or type the quote.")).toBeInTheDocument()
  })

  it('retakeOpensTheCameraAgainAndKeepsThePhotoUntilANewOne', async () => {
    const user = userEvent.setup()
    render(<QuoteList store={store} bookId="b1" pageReader={readerOf(async () => ({ words: page, size }))} />)
    await add(user)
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
    await add(user)
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByText("Couldn't read the page. Check your connection and try again, or type the quote.")).toBeInTheDocument()
    await user.upload(screen.getByLabelText('From a photo'), photo)
    expect(await screen.findByRole('button', { name: 'Use this' })).toBeInTheDocument()
    // One reader (and its memory) for both photos: a failed read doesn't start another.
    expect(pageReader).toHaveBeenCalledTimes(1)
  })

  it('theInputAsksForTheCamera', () => {
    render(<QuoteList store={store} bookId="b1" />)
    fireEvent.click(screen.getByRole('button', { name: 'Add a quote' }))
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
    await user.click(screen.getByRole('button', { name: 'Edit quote 1' }))
    await user.click(screen.getByRole('button', { name: 'Delete quote' }))
    expect(store.quotes('b1').map((q) => q.id)).toEqual(['q2'])
    expect(screen.getByText('Quote deleted')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.quotes('b1')).toEqual(before)
  })
})
