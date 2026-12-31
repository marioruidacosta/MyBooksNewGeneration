import 'fake-indexeddb/auto'
import type { Lookup } from '../add/lookup'
import type { CoverSources } from '../covers/coverSuggestion'
import { IDBFactory } from 'fake-indexeddb'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { CoverStorage } from '../covers/storage'
import { rowKey, type SyncApi } from '../sync/api'
import { readingsOf } from '../readings/keep'
import type { Book, SyncRow } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { Publisher } from '../share/publisher'
import { SharingContext } from '../share/SharingContext'
import { AtAGlance } from './AtAGlance'
import { BookPage } from './BookPage'
import { ToastProvider } from '../ui/Toast'
import { PHONE_QUERY } from '../ui/usePhone'
import { UP_NEXT, UP_NEXT_FULL } from '../upnext/list'

const T = 15_000

function makeApi(rows: SyncRow[] = []): SyncApi {
  return {
    pull: async (after) => (after === 0 ? { rows, last: rows.length } : { rows: [], last: after }),
    push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
    onPing: () => () => {},
  }
}

function book(over: Partial<Book> = {}): Book {
  return {
    id: '1', isbn: null, title: 'Blindness', authors: 'José Saramago', publisher: null, publishedYear: null,
    pageCount: null, coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 7,
    dateRead: null, dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null,
    seriesNumber: null, lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

const stores: LibraryStore[] = []

async function open(b: Book = book(), rows: SyncRow[] = []) {
  const store = new LibraryStore({ api: makeApi(rows), owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  stores.push(store)
  await store.load()
  store.create(b)
  return store
}

function fakeStorage() {
  const upload = vi.fn(async () => ({ error: null as { message: string } | null }))
  const createSignedUrls = vi.fn(async (paths: string[]) => ({
    data: paths.map((path) => ({ path, signedUrl: `https://signed.example/${path}`, error: null })),
    error: null,
  }))
  const storage: CoverStorage = { from: () => ({ upload, createSignedUrls }) }
  return { storage, upload, createSignedUrls }
}

const jpeg = () => new Blob(['jpeg'], { type: 'image/jpeg' })

const noCovers: CoverSources = { readerCover: async () => null, catalogueCover: async () => null }

function show(store: LibraryStore, extra: { shrink?: (f: Blob) => Promise<Blob>; coverSources?: CoverSources; lookup?: Lookup } = {}) {
  const fake = fakeStorage()
  const shrink = extra.shrink ?? vi.fn(async () => jpeg())
  render(<BookPage store={store} owner="u1" id="1" storage={fake.storage} shrink={shrink} onBack={() => {}} coverSources={extra.coverSources ?? noCovers} lookup={extra.lookup} />)
  return { ...fake, shrink }
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
})

afterEach(async () => {
  vi.restoreAllMocks()
  await Promise.all(stores.splice(0).map((s) => s.close()))
})

describe('BookPage', () => {
  it('onAPhoneTheCoverIsASliderAsInTheApp', async () => {
    window.matchMedia = ((q: string) => ({
      matches: q === PHONE_QUERY, media: q, addEventListener: () => {}, removeEventListener: () => {},
    })) as unknown as typeof window.matchMedia
    try {
      show(await open())
      expect(await screen.findByRole('tablist', { name: 'Cover, details and author' })).toBeInTheDocument()
    } finally {
      // @ts-expect-error jsdom has no matchMedia.
      delete window.matchMedia
    }
  }, T)

  it('onADeskTheCoverStaysAsItWas', async () => {
    show(await open())
    expect(await screen.findByRole('heading', { name: 'Blindness' })).toBeInTheDocument()
    expect(screen.queryByRole('tablist', { name: 'Cover, details and author' })).not.toBeInTheDocument()
  }, T)

  it('aBookInToReadJoinsUpNextAndLeavesItFromItsOwnPage', async () => {
    const store = await open()
    const user = userEvent.setup({ delay: null })
    show(store)
    await user.click(screen.getByRole('button', { name: 'Add to Up next' }))
    expect(store.pref(UP_NEXT)).toBe('1')
    await user.click(screen.getByRole('button', { name: 'Remove from Up next' }))
    expect(store.pref(UP_NEXT)).toBeNull()
    act(() => store.edit('books', '1', { status: 'READ' }))
    expect(screen.queryByRole('button', { name: 'Add to Up next' })).not.toBeInTheDocument()
  }, T)

  it('withFiveBooksInUpNextTheBookPageSaysSo', async () => {
    const store = await open()
    const five = ['a', 'b', 'c', 'd', 'e']
    act(() => {
      five.forEach((id) => store.create(book({ id, title: id })))
      store.setPref(UP_NEXT, five.join('\n'))
    })
    const user = userEvent.setup({ delay: null })
    render(<ToastProvider><BookPage store={store} owner="u1" id="1" storage={fakeStorage().storage} onBack={() => {}} coverSources={noCovers} /></ToastProvider>)
    await user.click(screen.getByRole('button', { name: 'Add to Up next' }))
    expect(await screen.findByText(UP_NEXT_FULL)).toBeInTheDocument()
    expect(store.pref(UP_NEXT)).toBe(five.join('\n'))
  }, T)

  it('aReviewOverTheLimitIsNotSaved', async () => {
    const store = await open(book({ review: 'fine' }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    const box = screen.getByLabelText('Review')
    expect(box).toHaveAttribute('maxlength', '2000')
    expect(screen.getByLabelText('Title')).toHaveAttribute('maxlength', '300')
    // A value that arrives longer than the box allows (not typed) is refused with a short message.
    await user.click(box)
    fireEvent.change(box, { target: { value: 'x'.repeat(2001) } })
    await user.tab()
    expect(edit).not.toHaveBeenCalled()
    expect(store.book('1')?.review).toBe('fine')
    expect(screen.getByRole('alert')).toHaveTextContent('Review is too long (2000 characters at most)')

    // A value within the limit saves.
    await user.click(box)
    fireEvent.change(box, { target: { value: 'x'.repeat(2000) } })
    await user.tab()
    expect(store.book('1')?.review).toBe('x'.repeat(2000))
  }, T)

  it('everyFieldSavesOnBlur', async () => {
    const store = await open()
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    const cases: [label: string, typed: string, field: string, value: unknown][] = [
      ['Title', ' Ensaio', 'title', 'Blindness Ensaio'],
      ['Authors', ' & Co', 'authors', 'José Saramago & Co'],
      ['ISBN', '9789722015981', 'isbn', '9789722015981'],
      ['Publisher', 'Caminho', 'publisher', 'Caminho'],
      ['Year', '1995', 'published_year', 1995],
      ['Pages', '310', 'page_count', 310],
      ['Edition', '2ª ed', 'edition', '2ª ed'],
      ['Translator', 'Ana Lopes', 'translator', 'Ana Lopes'],
      ['Series', 'Saga', 'series', 'Saga'],
      ['Series number', '2', 'series_number', '2'],
      ['Description', 'A plague of white', 'description', 'A plague of white'],
      ['Notes', 'my note', 'notes', 'my note'],
      ['Review', 'great', 'review', 'great'],
      ['Finished', '03/02/2026', 'date_read', new Date(2026, 1, 3).getTime()],
      ['Current page', '12', 'current_page', 12],
      ['Progress (%)', '40', 'progress_percent', 40],
    ]
    for (const [label, typed, field, value] of cases) {
      edit.mockClear()
      // The percentage already holds what the current page set just before.
      if (field === 'progress_percent') await user.clear(screen.getByLabelText(label))
      await user.type(screen.getByLabelText(label), typed)
      await user.tab()
      expect(edit, label).toHaveBeenCalledTimes(1)
      // The page also sets the percentage that follows from the 310 pages typed above.
      const expected = field === 'current_page' ? { current_page: 12, progress_percent: 3 } : { [field]: value }
      expect(edit.mock.calls[0][2], label).toEqual(expected)
    }
    const saved = store.book('1')!
    expect(saved.title).toBe('Blindness Ensaio')
    expect(saved.pageCount).toBe(310)
  }, T)

  it('tabbingThroughEveryFieldEditsNothing', async () => {
    const store = await open(book({ title: 'Blindness', tags: ['a'], dateStarted: Date.UTC(2026, 0, 2, 15) }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.click(screen.getByLabelText('Title'))
    for (let i = 0; i < 40; i++) await user.tab()
    expect(edit).not.toHaveBeenCalled()
  }, T)

  it('retypingTheSameValueEditsNothing', async () => {
    // 23:30 UTC is another local day east of Greenwich.
    const read = Date.UTC(2026, 0, 2, 23, 30)
    const store = await open(book({ dateRead: read, pageCount: 310, publishedYear: 1995, tags: ['a', 'b'] }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    const same: [string, string][] = [
      // Written out: 23:30 UTC on 2 Jan is 3 Jan in Auckland.
      ['Finished', '03/01/2026'], ['Pages', '310'], ['Year', '1995'],
    ]
    for (const [label, text] of same) {
      const box = screen.getByLabelText(label)
      // The page shows exactly this text to begin with.
      expect(box, label).toHaveValue(label === 'Pages' || label === 'Year' ? Number(text) : text)
      await user.clear(box)
      await user.type(box, text)
      await user.tab()
    }
    expect(edit).not.toHaveBeenCalled()
  }, T)

  it('typingANewDateStoresLocalMidnight', async () => {
    const store = await open()
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.type(screen.getByLabelText('Finished'), '06/03/2026')
    await user.tab()

    expect(edit).toHaveBeenCalledTimes(1)
    expect(edit.mock.calls[0][2]).toEqual({ date_read: new Date(2026, 2, 6).getTime() })
  }, T)

  it('clearingAFieldSavesNullOrEmptyAsTheRowHasIt', async () => {
    const store = await open(book({ publisher: 'Caminho', pageCount: 310, notes: 'x' }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.clear(screen.getByLabelText('Publisher'))
    await user.clear(screen.getByLabelText('Pages'))
    await user.clear(screen.getByLabelText('Notes'))
    await user.tab()
    expect(edit.mock.calls.map((c) => c[2])).toEqual([
      { publisher: null }, { page_count: null }, { notes: '' },
    ])
  }, T)

  it('statusAndScoreLikeTheApp', async () => {
    const store = await open()
    const user = userEvent.setup({ delay: null })
    vi.spyOn(Date, 'now').mockReturnValue(5_000_000)
    show(store)

    const status = screen.getByLabelText('Status')
    expect(within(status).getAllByRole('option').map((o) => o.textContent)).toEqual([
      'Reading', 'To read', 'Read', 'Did not finish', 'To buy',
    ])

    await user.selectOptions(status, 'Reading')
    expect(store.book('1')).toMatchObject({ status: 'READING', dateStarted: 5_000_000, dateRead: null })

    vi.spyOn(Date, 'now').mockReturnValue(6_000_000)
    await user.selectOptions(status, 'Read')
    expect(store.book('1')).toMatchObject({ status: 'READ', dateStarted: 5_000_000, dateRead: 6_000_000 })

    // A date already there is kept.
    await user.selectOptions(status, 'To buy')
    expect(store.book('1')).toMatchObject({ status: 'WISHLIST', dateRead: null, dateStarted: null })

    // Score: tap a star to set it, the same star again to clear it.
    await user.click(screen.getByRole('button', { name: '4 stars' }))
    expect(store.book('1')!.rating).toBe(4)
    expect(screen.getByRole('button', { name: '4 stars' })).toHaveAttribute('aria-pressed', 'true')
    await user.click(screen.getByRole('button', { name: '2 stars' }))
    expect(store.book('1')!.rating).toBe(2)
    await user.click(screen.getByRole('button', { name: '2 stars' }))
    expect(store.book('1')!.rating).toBeNull()
  }, T)

  /** One wrong tap on a status took page, percentage and start date with it, for good. */
  it('aStatusChangeCanBeUndoneWithItsProgress', async () => {
    const reading = book({ status: 'READING', dateStarted: 100, currentPage: 120, progressPercent: 40, pageCount: 300 })
    const store = await open(reading)
    const user = userEvent.setup({ delay: null })
    render(<ToastProvider><BookPage store={store} owner="u1" id="1" storage={fakeStorage().storage} onBack={() => {}} coverSources={noCovers} /></ToastProvider>)

    await user.selectOptions(screen.getByLabelText('Status'), 'To read')
    expect(store.book('1')).toMatchObject({ status: 'TO_READ', dateStarted: null, currentPage: null, progressPercent: null })
    expect(screen.getByText('Status changed to To read.')).toBeInTheDocument()
    // What was changed meanwhile stays.
    act(() => store.edit('books', '1', { rating: 4 }))
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.book('1')).toEqual({ ...reading, rating: 4 })
    expect(screen.getByLabelText('Status')).toHaveValue('READING')
  }, T)

  it('markAsReadCanBeUndone', async () => {
    const reading = book({ status: 'READING', dateStarted: 100, currentPage: 120, progressPercent: 40, pageCount: 300 })
    const store = await open(reading)
    const user = userEvent.setup({ delay: null })
    render(<ToastProvider><BookPage store={store} owner="u1" id="1" storage={fakeStorage().storage} onBack={() => {}} coverSources={noCovers} /></ToastProvider>)

    await user.click(screen.getByRole('button', { name: 'Mark as read' }))
    expect(store.book('1')!.status).toBe('READ')
    await user.click(within(screen.getByRole('dialog', { name: 'Finished!' })).getByRole('button', { name: 'Done' }))
    expect(screen.getByText('Status changed to Read.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.book('1')).toEqual(reading)
  }, T)

  it('aFinishedDateAlreadyThereIsKept', async () => {
    const store = await open(book({ status: 'READING', dateStarted: 100 }))
    vi.spyOn(Date, 'now').mockReturnValue(9_000_000)
    const user = userEvent.setup({ delay: null })
    show(store)
    await user.selectOptions(screen.getByLabelText('Status'), 'Read')
    expect(store.book('1')).toMatchObject({ status: 'READ', dateStarted: 100, dateRead: 9_000_000 })
  }, T)

  it('aQuoteOverTheLimitIsNotSaved', async () => {
    const store = await open()
    const user = userEvent.setup({ delay: null })
    show(store)
    const quotes = () => store.quotes('1')

    // Adding: the box stops at the limit, and a longer value that arrives anyway is refused with a message.
    const box = screen.getByLabelText('New quote')
    expect(box).toHaveAttribute('maxlength', '5000')
    fireEvent.change(box, { target: { value: 'x'.repeat(5001) } })
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(quotes()).toHaveLength(0)
    expect(screen.getByRole('alert')).toHaveTextContent('New quote is too long (5000 characters at most)')

    // Editing: same rule.
    fireEvent.change(box, { target: { value: 'short' } })
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(quotes()).toHaveLength(1)
    const text = screen.getByLabelText('Quote 1 text')
    expect(text).toHaveAttribute('maxlength', '5000')
    await user.click(text)
    fireEvent.change(text, { target: { value: 'y'.repeat(5001) } })
    await user.tab()
    expect(quotes()[0].text).toBe('short')
  }, T)

  it('aNegativeQuotePageSaysSo', async () => {
    const user = userEvent.setup({ delay: null })
    const store = await open()
    show(store)
    await user.type(screen.getByLabelText('New quote'), 'Rain')
    await user.type(screen.getByLabelText('Quote page'), '-3')
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(screen.getByRole('alert')).toHaveTextContent('The page must be 0 or more.')
    expect(store.quotes('1')).toHaveLength(0)
    await user.clear(screen.getByLabelText('Quote page'))
    await user.type(screen.getByLabelText('Quote page'), '1.5')
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(screen.getByRole('alert')).toHaveTextContent('The page must be a whole number.')
  })

  it('quotesAddEditDelete', async () => {
    const store = await open()
    const user = userEvent.setup({ delay: null })
    show(store)
    const quotes = () => store.quotes('1')

    await user.type(screen.getByLabelText('New quote'), 'It is raining')
    await user.type(screen.getByLabelText('Quote page'), '12')
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(quotes()).toHaveLength(1)
    expect(quotes()[0]).toMatchObject({ bookId: '1', text: 'It is raining', page: 12 })
    expect(screen.getByLabelText('New quote')).toHaveValue('')

    // An empty one isn't added.
    await user.click(screen.getByRole('button', { name: 'Add quote' }))
    expect(quotes()).toHaveLength(1)

    const edit = vi.spyOn(store, 'edit')
    const text = screen.getByLabelText('Quote 1 text')
    await user.click(text)
    await user.tab()
    expect(edit).not.toHaveBeenCalled()
    await user.type(text, ' hard')
    await user.tab()
    expect(quotes()[0].text).toBe('It is raining hard')
    await user.clear(screen.getByLabelText('Quote 1 page'))
    await user.tab()
    expect(quotes()[0].page).toBeNull()

    await user.click(screen.getByRole('button', { name: 'Delete quote 1' }))
    expect(quotes()).toHaveLength(0)
    expect(screen.queryByLabelText('Quote 1 text')).not.toBeInTheDocument()
  }, T)

  it('droppingAnImageUploadsAndMarksPhoto', async () => {
    const store = await open()
    const { upload, shrink } = show(store)
    const file = new File(['png'], 'cover.png', { type: 'image/png' })

    fireEvent.drop(screen.getByRole('main'), { dataTransfer: { files: [file], types: ['Files'] } })

    await waitFor(() => expect(store.book('1')!.coverUrl).toBe('photo'))
    expect(shrink).toHaveBeenCalledWith(file)
    expect(upload).toHaveBeenCalledTimes(1)
    expect(upload.mock.calls[0]).toEqual([
      'u1/1.jpg', expect.any(Blob), { upsert: true, contentType: 'image/jpeg' },
    ])
  }, T)

  it('aSecondUploadRestampsCoverUrl', async () => {
    const store = await open(book({ coverUrl: 'photo' }))
    const changes: string[] = []
    store.onLocalChange((table, before, after) => {
      if (table === 'books' && before && after && before.coverUrl === after.coverUrl) changes.push('cover re-stamped')
    })
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    const { upload } = show(store)

    await user.upload(screen.getByLabelText('Upload cover'), new File(['x'], 'b.png', { type: 'image/png' }))
    await waitFor(() => expect(upload).toHaveBeenCalledTimes(1))
    await waitFor(() => expect(changes).toHaveLength(1))
    expect(edit).toHaveBeenCalledWith('books', '1', { cover_url: 'photo' }, { restamp: ['cover_url'] })

    await user.upload(screen.getByLabelText('Upload cover'), new File(['y'], 'c.png', { type: 'image/png' }))
    await waitFor(() => expect(changes).toHaveLength(2))
    expect(store.book('1')!.coverUrl).toBe('photo')
  }, T)

  it('aFailedUploadIsShownAndChangesNothing', async () => {
    const store = await open()
    const { upload } = show(store, { shrink: async () => jpeg() })
    upload.mockResolvedValueOnce({ error: { message: 'bucket says no' } })
    const user = userEvent.setup({ delay: null })
    await user.upload(screen.getByLabelText('Upload cover'), new File(['x'], 'b.png', { type: 'image/png' }))
    expect(await screen.findByRole('alert')).toHaveTextContent("The cover couldn't be saved. Check your connection and try again.")
    expect(store.book('1')!.coverUrl).toBeNull()
  }, T)

  it('aPastedLinkSetsTheCoverAndRemoveClearsIt', async () => {
    const store = await open()
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.type(screen.getByLabelText('Cover link'), 'https://example.com/c.jpg')
    await user.click(screen.getByRole('button', { name: 'Use link' }))
    expect(store.book('1')!.coverUrl).toBe('https://example.com/c.jpg')
    expect(screen.getByRole('img', { name: 'Cover of Blindness' })).toHaveAttribute('src', 'https://example.com/c.jpg')

    await user.click(screen.getByRole('button', { name: 'Remove cover' }))
    expect(store.book('1')!.coverUrl).toBeNull()
  }, T)

  it('aPhotoIsShownThroughASignedLink', async () => {
    const store = await open(book({ coverUrl: 'photo' }))
    const { createSignedUrls } = show(store)
    // The generated cover shows until the link arrives.
    await waitFor(() =>
      expect(screen.getByRole('img', { name: 'Cover of Blindness' })).toHaveAttribute('src', 'https://signed.example/u1/1.jpg'),
    )
    expect(createSignedUrls).toHaveBeenCalledWith(['u1/1.jpg'], 3600)
  }, T)

  it('ebookOnAPhoneIsShownReadOnly', async () => {
    const rows: SyncRow[] = [
      {
        table: 'ebooks', id: '1', seq: 1, times: { format: 5 },
        fields: { format: 'EPUB', file_name: 'blindness.epub', size: 1234, deleted: false },
      },
    ]
    const store = await open(book(), rows)
    show(store)
    // In a browser tab the phone's ebook is shown, with Read disabled (it is read in the app on the phone).
    expect(screen.getByText(/On a phone: blindness\.epub/)).toBeInTheDocument()
    const section = screen.getByRole('region', { name: 'Where it is' })
    expect(section.querySelector('input:not([type=radio]), textarea')).toBeNull()
    // No section of its own, and no second line in the summary.
    expect(screen.queryByRole('heading', { name: 'Ebook' })).not.toBeInTheDocument()
    expect(screen.queryByText(/^Ebook:/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Read now' })).toBeDisabled()
  }, T)

  it('aPaperBookHasNoEbookOptions', async () => {
    const store = await open()
    show(store)
    expect(screen.queryByText(/On a phone/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Read now' })).not.toBeInTheDocument()
  }, T)

  it('aMissingBookSaysSo', async () => {
    const store = await open()
    render(<BookPage store={store} owner="u1" id="nope" storage={fakeStorage().storage} onBack={() => {}} />)
    expect(screen.getByText(/isn.t in your library/)).toBeInTheDocument()
  }, T)

  it('saysWhetherTheBookIsSharedWithFriends', async () => {
    const store = await open()
    const shared = ['1']
    const client = { rpc: async () => ({ data: shared, error: null }) }
    const publisher = new Publisher({ store, client, debounceMs: 0, owner: 'u1', currentOwner: () => 'u1' })
    await publisher.start()
    const fake = fakeStorage()
    const { unmount } = render(
      <SharingContext.Provider value={publisher}>
        <BookPage store={store} owner="u1" id="1" storage={fake.storage} onBack={() => {}} />
      </SharingContext.Provider>,
    )
    expect(screen.getByText('Shared with friends')).toBeInTheDocument()
    expect(screen.queryByRole('checkbox', { name: /shared/i })).not.toBeInTheDocument()
    unmount()
    publisher.stop()
    shared.length = 0
    const second = new Publisher({ store, client, debounceMs: 0, owner: 'u1', currentOwner: () => 'u1' })
    await second.start()
    render(
      <SharingContext.Provider value={second}>
        <BookPage store={store} owner="u1" id="1" storage={fake.storage} onBack={() => {}} />
      </SharingContext.Provider>,
    )
    expect(screen.getByText('Not shared')).toBeInTheDocument()
    second.stop()
  }, T)

  it('addingAQuoteExplainsWhatsMissing', async () => {
    const store = await open()
    const user = userEvent.setup({ delay: null })
    show(store)
    const add = () => user.click(screen.getByRole('button', { name: 'Add quote' }))

    await add()
    expect(screen.getByRole('alert')).toHaveTextContent('Write the quote first.')
    expect(store.quotes('1')).toHaveLength(0)

    await user.type(screen.getByLabelText('New quote'), 'It is raining')
    await user.type(screen.getByLabelText('Quote page'), '1.5')
    await add()
    expect(screen.getByRole('alert')).toHaveTextContent('The page must be a whole number.')
    expect(store.quotes('1')).toHaveLength(0)

    // Fixed, it adds and the message goes.
    await user.clear(screen.getByLabelText('Quote page'))
    await user.type(screen.getByLabelText('Quote page'), '3')
    await add()
    expect(store.quotes('1')).toHaveLength(1)
    expect(screen.queryByRole('alert')).toBeNull()
  }, T)

  it('progressOver100IsTheEndAndAsksToMarkRead', async () => {
    const store = await open(book({ status: 'READING', progressPercent: 40 }))
    const user = userEvent.setup({ delay: null })
    show(store)
    const box = screen.getByLabelText('Progress (%)')
    await user.clear(box)
    await user.type(box, '150')
    await user.tab()
    expect(store.book('1')?.progressPercent).toBe(100)
    await user.click(within(screen.getByRole('dialog', { name: 'Finished?' })).getByRole('button', { name: 'Not yet' }))
    expect(store.book('1')?.status).toBe('READING')

    await user.clear(box)
    await user.type(box, '100')
    await user.tab()
    expect(store.book('1')?.progressPercent).toBe(100)
    expect(screen.queryByRole('alert')).toBeNull()
  }, T)

  it('addingATagChipSavesIt', async () => {
    const store = await open(book({ tags: ['a'] }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    const box = screen.getByLabelText('Tags')
    await user.type(box, 'novel{Enter}')
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['a', 'novel'] })
    expect(box).toHaveValue('')
    // A comma adds one too; a tag already there is not added twice, and nothing is saved for it.
    await user.type(box, 'portugal,')
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['a', 'novel', 'portugal'] })
    edit.mockClear()
    await user.type(box, 'novel{Enter}')
    expect(edit).not.toHaveBeenCalled()
    expect(store.book('1')?.tags).toEqual(['a', 'novel', 'portugal'])
    expect(screen.getByRole('button', { name: 'Remove tag portugal' })).toBeInTheDocument()

    // Past the server's limit a tag is refused with the usual message.
    fireEvent.change(box, { target: { value: 'x'.repeat(2000) } })
    await user.keyboard('{Enter}')
    expect(edit).not.toHaveBeenCalled()
    expect(screen.getByRole('alert')).toHaveTextContent('Tags is too long (2000 characters at most)')
  }, T)

  it('removingATagChipSavesIt', async () => {
    const store = await open(book({ tags: ['a', 'b', 'c'] }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.click(screen.getByRole('button', { name: 'Remove tag b' }))
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['a', 'c'] })
    expect(screen.queryByRole('button', { name: 'Remove tag b' })).not.toBeInTheDocument()

    // Backspace in the empty box removes the last chip; with text in it, it only edits the text.
    const box = screen.getByLabelText('Tags')
    await user.type(box, 'x{Backspace}')
    expect(edit).toHaveBeenCalledTimes(1)
    await user.keyboard('{Backspace}')
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['a'] })
    expect(store.book('1')?.tags).toEqual(['a'])
  }, T)

  it('tagSuggestionsComeFromTheLibrary', async () => {
    const store = await open(book({ tags: ['a'] }))
    store.create(book({ id: '2', title: 'Other', tags: ['sci-fi', 'a', 'old'] }))
    show(store)

    const box = screen.getByLabelText('Tags')
    const list = document.getElementById(box.getAttribute('list') ?? 'none')
    expect(list?.tagName).toBe('DATALIST')
    // The library's tags, without the ones this book already has.
    expect(Array.from(list!.querySelectorAll('option')).map((o) => o.getAttribute('value'))).toEqual(['old', 'sci-fi'])
  }, T)

  it('startedIsShownAndNotTyped', async () => {
    const store = await open(book({ status: 'TO_READ' }))
    const user = userEvent.setup({ delay: null })
    show(store)
    const reading = screen.getByRole('group', { name: 'Reading' })
    expect(reading).toHaveTextContent('Start date not set')
    expect(screen.queryByLabelText('Started')).not.toBeInTheDocument()
    vi.spyOn(Date, 'now').mockReturnValue(new Date(2026, 10, 3, 12).getTime())
    await user.selectOptions(screen.getByLabelText('Status'), 'Reading')
    expect(reading).toHaveTextContent('Started on 3 Nov 2026')
    expect(within(reading).getByLabelText('Finished')).toBeInTheDocument()
  }, T)

  it('lendingIsAsInTheApp', async () => {
    const store = await open()
    show(store)
    expect(screen.getByRole('button', { name: 'Lend this book' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Lent on')).not.toBeInTheDocument()
  }, T)

  it('atAGlanceShowsProgressAndDates', async () => {
    const store = await open(book({
      status: 'READING', pageCount: 248, currentPage: 132, progressPercent: 53,
      dateStarted: new Date(2026, 9, 27).getTime(), lentTo: 'Carla', lentOn: new Date(2026, 2, 3).getTime(),
    }))
    show(store)

    const glance = screen.getByRole('complementary', { name: 'At a glance' })
    expect(within(glance).getByRole('progressbar')).toHaveAttribute('aria-valuenow', '53')
    expect(glance).toHaveTextContent('Page 132 of 248')
    expect(glance).toHaveTextContent('Started27 Oct 2026')
    expect(glance).toHaveTextContent('Lent to Carla since 3 Mar 2026')
  }, T)

  it('atAGlanceSaysWhereABookWasLeft', async () => {
    const store = await open(book({ status: 'DID_NOT_FINISH', pageCount: 248, currentPage: 132, progressPercent: 53 }))
    show(store)
    expect(screen.getByRole('complementary', { name: 'At a glance' })).toHaveTextContent('Stopped on page 132 of 248')
  }, T)

  it('atAGlanceHasNoPageButtonTagsOrMarkAsRead', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200, tags: ['nobel'] }))
    show(store)
    const glance = screen.getByRole('complementary', { name: 'At a glance' })
    expect(within(glance).queryByRole('button', { name: /on page/ })).not.toBeInTheDocument()
    expect(within(glance).queryByRole('button', { name: 'Mark as read' })).not.toBeInTheDocument()
    expect(within(glance).queryByRole('list', { name: 'Book tags' })).not.toBeInTheDocument()
    expect(glance).not.toHaveTextContent('nobel')
  }, T)

  it('atAGlanceKeepsItsOrder', () => {
    render(
      <AtAGlance
        book={book({ status: 'READING', dateStarted: new Date(2026, 9, 27).getTime() })}
        suggest={<button type="button">Suggest to a friend</button>}
        whereItIs={<button type="button">Where it is</button>}
      />,
    )
    const inOrder = [
      screen.getByText('Started', { selector: 'dt' }), // not the stamp, which only one look shows
      screen.getByRole('button', { name: 'Suggest to a friend' }),
      screen.getByRole('button', { name: 'Where it is' }),
    ]
    for (let i = 1; i < inOrder.length; i++) {
      expect(inOrder[i - 1].compareDocumentPosition(inOrder[i]) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    }
  })

  it('markAsReadIsInTheReadingSection', async () => {
    const store = await open(book({ status: 'READING' }))
    show(store)
    const reading = screen.getByRole('group', { name: 'Reading' })
    expect(within(reading).getByRole('button', { name: 'Mark as read' })).toBeInTheDocument()
  }, T)

  it('markAsReadSetsTheStatusAndDate', async () => {
    const store = await open(book({ status: 'READING', dateStarted: 100, pageCount: 300, currentPage: 120, progressPercent: 40 }))
    vi.spyOn(Date, 'now').mockReturnValue(9_000_000)
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.click(screen.getByRole('button', { name: 'Mark as read' }))

    // Read to the end: the last page and 100%.
    expect(store.book('1')).toMatchObject({ status: 'READ', dateStarted: 100, dateRead: 9_000_000, currentPage: 300, progressPercent: 100 })
    expect(screen.queryByRole('button', { name: 'Mark as read' })).not.toBeInTheDocument()
  }, T)

  it('finishingABookAsksForTheScoreAndWhatToRemember', async () => {
    const store = await open(book({ status: 'READING', notes: 'Lent by Ana.' }))
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.click(screen.getByRole('button', { name: 'Mark as read' }))
    const done = screen.getByRole('dialog', { name: 'Finished!' })
    expect(done).toHaveTextContent('Blindness')
    expect(done).toHaveTextContent(`That's 1 book in ${String(new Date().getFullYear())}`)
    await user.click(within(done).getByRole('button', { name: '4 stars' }))
    await user.type(within(done).getByLabelText('What will you remember?'), 'The white blindness.')
    await user.click(within(done).getByRole('button', { name: 'Done' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(store.book('1')).toMatchObject({ status: 'READ', rating: 4, notes: 'Lent by Ana.\n\nThe white blindness.' })
  }, T)

  it('theScoreAndTheNoteOfAFinishedBookCanBeLeftEmpty', async () => {
    const store = await open(book({ status: 'READING', notes: 'Lent by Ana.' }))
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.selectOptions(screen.getByLabelText('Status'), 'Read')
    await user.click(within(screen.getByRole('dialog', { name: 'Finished!' })).getByRole('button', { name: 'Done' }))
    expect(store.book('1')).toMatchObject({ status: 'READ', rating: null, notes: 'Lent by Ana.' })
  }, T)

  it('whatWasTypedIsKeptWhenTheFinishedDialogIsClosed', async () => {
    const store = await open(book({ status: 'READING' }))
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.click(screen.getByRole('button', { name: 'Mark as read' }))
    await user.type(screen.getByLabelText('What will you remember?'), 'The rain{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(store.book('1')?.notes).toBe('The rain')
  }, T)

  it('readingABookAgainKeepsTheReadingBefore', async () => {
    const finished = new Date(2024, 2, 12).getTime()
    const store = await open(book({ status: 'READ', dateStarted: 100, dateRead: finished, currentPage: 300, progressPercent: 100 }))
    vi.spyOn(Date, 'now').mockReturnValue(9_000_000)
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.selectOptions(screen.getByLabelText('Status'), 'Reading')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(store.book('1')).toMatchObject({ status: 'READING', dateStarted: 9_000_000, dateRead: null, currentPage: null, progressPercent: 0 })
    expect(readingsOf(store, '1')).toEqual([{ started: 100, finished }])
  }, T)

  it('theCurrentPageAlsoSetsThePercentage', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200 }))
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.type(screen.getByLabelText('Current page'), '50')
    await user.tab()

    expect(store.book('1')).toMatchObject({ currentPage: 50, progressPercent: 25 })
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '25')
  }, T)

  it('theLastPageAsksToMarkRead', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200 }))
    vi.spyOn(Date, 'now').mockReturnValue(9_000_000)
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.type(screen.getByLabelText('Current page'), '200')
    await user.tab()
    await user.click(within(screen.getByRole('dialog', { name: 'Finished?' })).getByRole('button', { name: 'Mark as read' }))

    expect(store.book('1')).toMatchObject({ status: 'READ', dateRead: 9_000_000, currentPage: 200, progressPercent: 100 })
  }, T)

  it('withoutAPageCountThePercentageIsKept', async () => {
    const store = await open(book({ status: 'READING', progressPercent: 30 }))
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.type(screen.getByLabelText('Current page'), '50')
    await user.tab()

    expect(store.book('1')).toMatchObject({ currentPage: 50, progressPercent: 30 })
  }, T)

  it('clearingTheCurrentPageKeepsThePercentage', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200, currentPage: 50, progressPercent: 25 }))
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.clear(screen.getByLabelText('Current page'))
    await user.tab()

    expect(store.book('1')).toMatchObject({ currentPage: null, progressPercent: 25 })
  }, T)

  it('aCommittedFieldShowsSaved', async () => {
    const store = await open(book({ publisher: 'Caminho', tags: ['a'] }))
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
    try {
      show(store)
      const box = screen.getByLabelText('Publisher')

      // Nothing changed: nothing shown.
      fireEvent.change(box, { target: { value: 'Caminho' } })
      fireEvent.blur(box)
      expect(screen.queryByText('Saved')).not.toBeInTheDocument()

      fireEvent.change(box, { target: { value: 'Dom Quixote' } })
      fireEvent.blur(box)
      expect(screen.getByText('Saved')).toBeInTheDocument()
      expect(screen.getByText('Saved').closest('[role="status"]')).not.toBeNull()
      expect(store.book('1')?.publisher).toBe('Dom Quixote')
      act(() => {
        vi.advanceTimersByTime(2100)
      })
      expect(screen.queryByText('Saved')).not.toBeInTheDocument()

      // A date shows it too; a date retyped as it was does not.
      const finished = screen.getByLabelText('Finished')
      fireEvent.change(finished, { target: { value: '02/01/2026' } })
      fireEvent.blur(finished)
      expect(screen.getAllByText('Saved')).toHaveLength(1)
      act(() => {
        vi.advanceTimersByTime(2100)
      })
      fireEvent.change(finished, { target: { value: '2/1/26' } })
      fireEvent.blur(finished)
      expect(screen.queryByText('Saved')).not.toBeInTheDocument()

      // So does a tag chip.
      fireEvent.change(screen.getByLabelText('Tags'), { target: { value: 'b,' } })
      expect(screen.getAllByText('Saved')).toHaveLength(1)
    } finally {
      vi.useRealTimers()
    }
  }, T)

  it('pastingAPictureUploadsTheCover', async () => {
    const store = await open()
    const { upload, shrink } = show(store)
    const file = new File(['png'], 'cover.png', { type: 'image/png' })

    // Focus in a text box: the paste is the text's, not the cover's.
    fireEvent.paste(screen.getByLabelText('Notes'), { clipboardData: { files: [file], types: ['Files'] } })
    expect(shrink).not.toHaveBeenCalled()

    fireEvent.paste(document.body, { clipboardData: { files: [file], types: ['Files'] } })

    await waitFor(() => expect(store.book('1')!.coverUrl).toBe('photo'))
    expect(shrink).toHaveBeenCalledWith(file)
    expect(upload).toHaveBeenCalledTimes(1)
    expect(screen.getByText('Or drop or paste a picture anywhere on this page.')).toBeInTheDocument()
  }, T)

  it('aQuoteEditThatSavesNothingShowsNoTick', async () => {
    const store = await open()
    store.createQuote({ id: 'q1', bookId: '1', text: 'It is raining', page: 5, dateAdded: 1, position: null, deleted: false })
    show(store)

    // Emptying a quote is refused; a page typed as 05 over 5 and a page that isn't one save nothing.
    const text = screen.getByLabelText('Quote 1 text')
    fireEvent.change(text, { target: { value: '' } })
    fireEvent.blur(text)
    const page = screen.getByLabelText('Quote 1 page')
    fireEvent.change(page, { target: { value: '05' } })
    fireEvent.blur(page)
    expect(store.quotes('1')[0]).toMatchObject({ text: 'It is raining', page: 5 })
    expect(screen.queryByText('Saved')).not.toBeInTheDocument()

    fireEvent.change(page, { target: { value: '6' } })
    fireEvent.blur(page)
    expect(store.quotes('1')[0].page).toBe(6)
    expect(screen.getAllByText('Saved')).toHaveLength(1)
  }, T)

  it('aDateTypoSaysHowToTypeIt', async () => {
    const store = await open(book({ dateRead: new Date(2026, 0, 2).getTime() }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    const box = screen.getByLabelText('Finished')
    await user.clear(box)
    await user.type(box, '10/27/2026')
    await user.tab()
    expect(edit).not.toHaveBeenCalled()
    expect(box).toHaveValue('02/01/2026')
    expect(screen.getByRole('alert')).toHaveTextContent('Type a date as dd/mm/yyyy')

    await user.type(box, '3')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  }, T)

  it('holdingBackspaceRemovesOneChip', async () => {
    const store = await open(book({ tags: ['a', 'b', 'c'] }))
    show(store)
    const box = screen.getByLabelText('Tags')
    box.focus()

    fireEvent.keyDown(box, { key: 'Backspace' })
    fireEvent.keyDown(box, { key: 'Backspace', repeat: true })
    fireEvent.keyDown(box, { key: 'Backspace', repeat: true })
    expect(store.book('1')?.tags).toEqual(['a', 'b'])

    // Enter while an input method is composing is not "add".
    fireEvent.change(box, { target: { value: 'ni' } })
    fireEvent.keyDown(box, { key: 'Enter', isComposing: true })
    expect(store.book('1')?.tags).toEqual(['a', 'b'])
  }, T)

  it('duplicateTagsShowOnceAndRemoveTogether', async () => {
    const store = await open(book({ tags: ['a', 'b', 'a'] }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    expect(screen.getAllByRole('button', { name: 'Remove tag a' })).toHaveLength(1)
    await user.click(screen.getByRole('button', { name: 'Remove tag a' }))
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['b'] })
  }, T)

  it('theTooLongAlertClearsWhenEditing', async () => {
    const store = await open(book({ tags: ['a'] }))
    const user = userEvent.setup({ delay: null })
    show(store)

    const box = screen.getByLabelText('Tags')
    await user.click(box)
    fireEvent.change(box, { target: { value: 'x'.repeat(2000) } })
    await user.keyboard('{Enter}')
    expect(screen.getByRole('alert')).toBeInTheDocument()
    await user.type(box, 'y')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    await user.keyboard('{Enter}')
    expect(screen.getByRole('alert')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Remove tag a' }))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  }, T)

  it('aBookWithoutACoverIsSuggestedOneAndCanUseIt', async () => {
    const store = await open(book({ isbn: '9789722015981', coverUrl: null }))
    const user = userEvent.setup({ delay: null })
    show(store, { coverSources: { readerCover: async () => null, catalogueCover: async () => 'https://covers.openlibrary.org/b/id/7-L.jpg' } })
    const suggestion = await screen.findByRole('group', { name: 'Suggested cover for Blindness' })
    expect(suggestion).toHaveTextContent('A cover from the book catalogues')
    await user.click(within(suggestion).getByRole('button', { name: 'Use this cover' }))
    expect(store.book('1')?.coverUrl).toBe('https://covers.openlibrary.org/b/id/7-L.jpg')
    expect(screen.queryByRole('group', { name: 'Suggested cover for Blindness' })).not.toBeInTheDocument()
  }, T)

  it('aBookWithACoverIsSuggestedNothing', async () => {
    const store = await open(book({ isbn: '9789722015981', coverUrl: 'https://covers.openlibrary.org/b/id/1-L.jpg' }))
    const readerCover = vi.fn(async () => null)
    show(store, { coverSources: { readerCover, catalogueCover: async () => null } })
    await Promise.resolve()
    expect(readerCover).not.toHaveBeenCalled()
  }, T)

  it('theKeypadSetsTheIsbnAndFillsOnlyEmptyFields', async () => {
    const store = await open(book({ isbn: null, publisher: null }))
    const lookupIsbn = vi.fn(async () => ({
      isbn: '9789720047144', title: 'Another title', authors: ['Someone else'], publisher: 'Caminho', year: 1995, pages: 300,
      coverUrl: null, description: null,
    }))
    const user = userEvent.setup({ delay: null })
    show(store, { lookup: { lookupIsbn, searchTitle: vi.fn(async () => []) } })
    await user.click(screen.getByRole('button', { name: 'Enter ISBN with the keypad' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '9720047144') await user.click(within(pad).getByRole('button', { name: d }))
    await user.click(within(pad).getByRole('button', { name: 'Look up' }))
    await waitFor(() => expect(store.book('1')?.publisher).toBe('Caminho'))
    // What the book had stays; only the empty fields are filled in.
    expect(store.book('1')).toMatchObject({ isbn: '9789720047144', title: 'Blindness', authors: 'José Saramago', publishedYear: 1995, pageCount: 300 })
  }, T)

  it('typingACompleteIsbnAlsoFillsTheEmptyFields', async () => {
    const store = await open(book({ isbn: null, publisher: null }))
    const lookupIsbn = vi.fn(async () => ({
      isbn: '9789720047144', title: 'Another title', authors: ['Someone else'], publisher: 'Caminho', year: 1995, pages: 300,
      coverUrl: null, description: null,
    }))
    const user = userEvent.setup({ delay: null })
    show(store, { lookup: { lookupIsbn, searchTitle: vi.fn(async () => []) } })
    await user.type(screen.getByLabelText('ISBN'), '978-972-0-04714-4')
    await user.tab()
    await waitFor(() => expect(store.book('1')?.publisher).toBe('Caminho'))
    expect(lookupIsbn).toHaveBeenCalledWith('9789720047144')
    expect(store.book('1')).toMatchObject({ title: 'Blindness', authors: 'José Saramago' })
  }, T)

  it('aBookIsDeletedFromItsPageAndUndoBringsItBackWithItsQuotes', async () => {
    const store = await open()
    store.createQuote({ id: 'q1', bookId: '1', text: 'First', page: 3, dateAdded: 1, position: null, deleted: false })
    const quotes = store.quotes('1')
    const confirm = vi.spyOn(window, 'confirm')
    const onBack = vi.fn()
    const user = userEvent.setup({ delay: null })
    render(<ToastProvider><BookPage store={store} owner="u1" id="1" storage={fakeStorage().storage} onBack={onBack} coverSources={noCovers} /></ToastProvider>)
    await user.click(screen.getByRole('button', { name: 'Delete book' }))
    expect(confirm).not.toHaveBeenCalled()
    expect(store.books()).toEqual([])
    expect(onBack).toHaveBeenCalledTimes(1)
    expect(screen.getByText('Deleted “Blindness”')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.book('1')).toEqual(book())
    expect(store.quotes('1')).toEqual(quotes)
  }, T)

  it('aBookWithAnEbookOnThePhoneAsksBeforeItIsDeleted', async () => {
    const store = await open()
    vi.spyOn(store, 'hasPhoneData').mockReturnValue(true)
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    const onBack = vi.fn()
    const user = userEvent.setup({ delay: null })
    render(<ToastProvider><BookPage store={store} owner="u1" id="1" storage={fakeStorage().storage} onBack={onBack} coverSources={noCovers} /></ToastProvider>)
    await user.click(screen.getByRole('button', { name: 'Delete book' }))
    expect(confirm).toHaveBeenCalledWith("This book has bookmarks or an e-book on your phone. Those won't come back with Undo. Delete anyway?")
    expect(store.book('1')).toBeDefined()
    expect(onBack).not.toHaveBeenCalled()
  }, T)

  it('unratedStarsAreOutlinesAndRatedOnesAreFull', async () => {
    const store = await open(book({ rating: 2 }))
    show(store)
    expect(screen.getByRole('group', { name: 'Score' })).toHaveTextContent('★★☆☆☆')
  }, T)
})
