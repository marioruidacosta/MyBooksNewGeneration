import 'fake-indexeddb/auto'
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

function show(store: LibraryStore, extra: { shrink?: (f: Blob) => Promise<Blob>; coverSources?: CoverSources } = {}) {
  const fake = fakeStorage()
  const shrink = extra.shrink ?? vi.fn(async () => jpeg())
  render(<BookPage store={store} owner="u1" id="1" storage={fake.storage} shrink={shrink} onBack={() => {}} coverSources={extra.coverSources ?? noCovers} />)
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

  it('theBookIsReadAndOnlyNotesAndReviewAreOpenForTyping', async () => {
    const store = await open(book({ status: 'READING', description: 'A plague of white', tags: ['nobel'] }))
    show(store)
    expect(screen.getAllByRole('textbox').map((b) => b.getAttribute('aria-label') ?? (b as HTMLInputElement).labels?.[0]?.textContent)).toEqual(['Page', 'Notes', 'Review'])
    expect(screen.queryByRole('spinbutton')).not.toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Description' })).toHaveTextContent('A plague of white')
    expect(within(screen.getByRole('region', { name: 'Tags' })).getByText('nobel')).toBeInTheDocument()
    expect(screen.queryByText('About the book')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Upload cover')).not.toBeInTheDocument()
  }, T)

  it('notesAndReviewSaveOnBlur', async () => {
    const store = await open()
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)
    expect(screen.getByLabelText('Notes')).toHaveAttribute('placeholder', 'Private: only you see them')
    for (const [label, typed, field] of [['Notes', 'my note', 'notes'], ['Review', 'great', 'review']]) {
      edit.mockClear()
      await user.type(screen.getByLabelText(label), typed)
      await user.tab()
      expect(edit.mock.calls.map((c) => c[2]), label).toEqual([{ [field]: typed }])
    }
    edit.mockClear()
    await user.clear(screen.getByLabelText('Notes'))
    await user.tab()
    expect(edit.mock.calls.map((c) => c[2])).toEqual([{ notes: '' }])
  }, T)

  it('aBookWithoutADescriptionHasNoSectionForIt', async () => {
    show(await open(book({ description: '  ' })))
    expect(screen.queryByRole('heading', { name: 'Description' })).not.toBeInTheDocument()
  }, T)

  it('editOpensTheEditPage', async () => {
    const store = await open()
    const onEdit = vi.fn()
    const user = userEvent.setup({ delay: null })
    render(<BookPage store={store} owner="u1" id="1" storage={fakeStorage().storage} onBack={() => {}} onEdit={onEdit} coverSources={noCovers} />)
    await user.click(screen.getByRole('button', { name: 'Edit book' }))
    expect(onEdit).toHaveBeenCalledTimes(1)
  }, T)

  it('onAComputerTheDetailsAreInAtAGlance', async () => {
    const added = new Date(2026, 10, 7).getTime()
    const store = await open(book({
      publisher: 'Caminho', edition: '2ª ed', translator: 'Ana Lopes', publishedYear: 1995, pageCount: 310, isbn: '9789722015981', dateAdded: added,
      status: 'READ', dateStarted: added, dateRead: added,
    }))
    show(store)
    const glance = screen.getByRole('complementary', { name: 'At a glance' })
    expect(within(glance).getByRole('heading', { name: 'Details' })).toBeInTheDocument()
    expect(within(glance).getAllByRole('term').map((t) => t.textContent)).toEqual(['Publisher', 'Edition', 'Translated by', 'Published', 'Pages', 'ISBN', 'Added'])
    expect(within(glance).getAllByRole('definition').at(-1)).toHaveTextContent('7 Nov 2026')
  }, T)

  it('onAPhoneTheDetailsStayInTheSlider', async () => {
    window.matchMedia = ((q: string) => ({ matches: q === PHONE_QUERY, media: q, addEventListener() {}, removeEventListener() {} })) as unknown as typeof window.matchMedia
    try {
      show(await open(book({ publisher: 'Caminho' })))
      expect(within(screen.getByRole('complementary', { name: 'At a glance' })).queryByText('Details')).not.toBeInTheDocument()
      expect(screen.getAllByText('Added')).toHaveLength(1)
    } finally {
      // @ts-expect-error jsdom has no matchMedia.
      delete window.matchMedia
    }
  }, T)

  it('tabbingThroughEveryFieldEditsNothing', async () => {
    const store = await open(book({ title: 'Blindness', tags: ['a'], dateStarted: Date.UTC(2026, 0, 2, 15) }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)

    for (let i = 0; i < 40; i++) await user.tab()
    expect(edit).not.toHaveBeenCalled()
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

  it('progressOver100IsTheEndAndAsksToMarkRead', async () => {
    const store = await open(book({ status: 'READING', progressPercent: 40 }))
    const user = userEvent.setup({ delay: null })
    show(store)
    // Known only as a percentage: that is what is asked for.
    const box = screen.getByRole('textbox', { name: '%' })
    await user.type(box, '150')
    await user.click(screen.getByRole('button', { name: 'Update' }))
    expect(store.book('1')?.progressPercent).toBe(100)
    await user.click(within(screen.getByRole('dialog', { name: 'Finished?' })).getByRole('button', { name: 'Not yet' }))
    expect(store.book('1')?.status).toBe('READING')
    expect(box).toHaveValue('')
  }, T)

  it('progressIsUpdatedAsAPageOrAPercentage', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200, dateStarted: new Date(2026, 11, 1).getTime() }))
    const user = userEvent.setup({ delay: null })
    show(store)
    const reading = screen.getByRole('group', { name: 'Reading' })
    expect(reading).toHaveTextContent('No progress yet')
    expect(within(reading).queryByRole('progressbar')).not.toBeInTheDocument()
    expect(within(reading).getByRole('button', { name: 'Update' })).toBeDisabled()

    // Enter does what Update does.
    await user.type(within(reading).getByRole('textbox', { name: 'Page' }), '50{Enter}')
    expect(store.book('1')).toMatchObject({ currentPage: 50, progressPercent: 25 })
    expect(reading).toHaveTextContent('Page 50 of 200 · 25%')
    expect(within(reading).getByRole('progressbar', { name: 'Blindness progress' })).toHaveAttribute('aria-valuenow', '25')
    expect(within(reading).getByRole('textbox', { name: 'Page' })).toHaveValue('')

    await user.click(within(reading).getByRole('radio', { name: '%' }))
    await user.type(within(reading).getByRole('textbox', { name: '%' }), '40')
    await user.click(within(reading).getByRole('button', { name: 'Update' }))
    expect(store.book('1')).toMatchObject({ currentPage: null, progressPercent: 40 })
    expect(reading).toHaveTextContent('40%')
  }, T)

  it('aPageThatIsNoNumberSaysSoAndChangesNothing', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200, currentPage: 50, progressPercent: 25 }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)
    const box = screen.getByRole('textbox', { name: 'Page' })
    await user.type(box, '1.5{Enter}')
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a page number')
    expect(box).toHaveValue('1.5')
    await user.click(screen.getByRole('radio', { name: '%' }))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.type(screen.getByRole('textbox', { name: '%' }), '{Enter}')
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a percentage')
    expect(edit).not.toHaveBeenCalled()
  }, T)

  it('theStartDateIsChangedInASheet', async () => {
    const started = new Date(2026, 11, 1, 9).getTime()
    const store = await open(book({ status: 'READING', dateStarted: started }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)
    await user.click(screen.getByRole('button', { name: 'Change the start date' }))
    let sheet = screen.getByRole('dialog', { name: 'Start date' })
    expect(within(sheet).getByLabelText('Started')).toHaveValue('2026-12-01')
    // As it was: the hour stays too.
    await user.click(within(sheet).getByRole('button', { name: 'Save' }))
    expect(edit).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Change the start date' }))
    sheet = screen.getByRole('dialog', { name: 'Start date' })
    fireEvent.change(within(sheet).getByLabelText('Started'), { target: { value: '' } })
    expect(within(sheet).getByRole('button', { name: 'Save' })).toBeDisabled()
    fireEvent.change(within(sheet).getByLabelText('Started'), { target: { value: '2026-11-20' } })
    await user.click(within(sheet).getByRole('button', { name: 'Save' }))
    expect(edit.mock.calls.map((c) => c[2])).toEqual([{ date_started: new Date(2026, 10, 20).getTime() }])
    expect(screen.getByRole('group', { name: 'Reading' })).toHaveTextContent('Started on 20 Nov 2026')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  }, T)

  it('readingSaysWhereABookWasLeft', async () => {
    show(await open(book({ status: 'DID_NOT_FINISH', pageCount: 248, currentPage: 132, progressPercent: 53 })))
    expect(screen.getByRole('group', { name: 'Reading' })).toHaveTextContent('Stopped on page 132 of 248 · 53%')
  }, T)

  it('atAGlanceHasNoProgressDatesOrStamp', async () => {
    show(await open(book({
      status: 'READING', pageCount: 248, currentPage: 132, progressPercent: 53, dateStarted: new Date(2026, 9, 27).getTime(), lentTo: 'Carla', lentOn: new Date(2026, 2, 3).getTime(),
    })))
    const glance = screen.getByRole('complementary', { name: 'At a glance' })
    expect(within(glance).queryByRole('progressbar')).not.toBeInTheDocument()
    expect(glance).not.toHaveTextContent('132')
    expect(glance).not.toHaveTextContent('27 Oct 2026')
    expect(glance).toHaveTextContent('Lent to Carla since 3 Mar 2026')
    // Card Catalogue's stamp stands by the progress; only a drawing, the date is read out beside it.
    const stamp = screen.getByRole('group', { name: 'Reading' }).querySelector('.stamp')
    expect(stamp).toHaveTextContent('Started27 Oct 2026')
    expect(stamp).toHaveAttribute('aria-hidden', 'true')
  }, T)

  it('addingATagChipSavesIt', async () => {
    const store = await open(book({ tags: ['a'] }))
    const edit = vi.spyOn(store, 'edit')
    const user = userEvent.setup({ delay: null })
    show(store)
    await user.click(screen.getByRole('button', { name: 'Add a tag' }))

    const box = screen.getByLabelText('Tags', { selector: 'input' })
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
    await user.click(screen.getByRole('button', { name: 'Add a tag' }))

    await user.click(screen.getByRole('button', { name: 'Remove tag b' }))
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['a', 'c'] })
    expect(screen.queryByRole('button', { name: 'Remove tag b' })).not.toBeInTheDocument()

    // Backspace in the empty box removes the last chip; with text in it, it only edits the text.
    const box = screen.getByLabelText('Tags', { selector: 'input' })
    await user.type(box, 'x{Backspace}')
    expect(edit).toHaveBeenCalledTimes(1)
    await user.keyboard('{Backspace}')
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['a'] })
    expect(store.book('1')?.tags).toEqual(['a'])
  }, T)

  it('addATagOpensTheTagsAndDoneClosesThem', async () => {
    const store = await open(book({ tags: ['a'] }))
    const user = userEvent.setup({ delay: null })
    show(store)
    const tags = screen.getByRole('region', { name: 'Tags' })
    expect(within(tags).queryByRole('button', { name: 'Remove tag a' })).not.toBeInTheDocument()
    await user.click(within(tags).getByRole('button', { name: 'Add a tag' }))
    // Ready to type, with a way to remove each.
    expect(within(tags).getByRole('combobox', { name: 'Tags' })).toHaveFocus()
    expect(within(tags).getByRole('button', { name: 'Remove tag a' })).toBeInTheDocument()
    await user.type(within(tags).getByRole('combobox', { name: 'Tags' }), 'novel')
    await user.click(within(tags).getByRole('button', { name: 'Done' }))
    // What was typed is added.
    expect(store.book('1')?.tags).toEqual(['a', 'novel'])
    expect(within(tags).queryByRole('combobox')).not.toBeInTheDocument()
    expect(within(tags).getByRole('button', { name: 'Add a tag' })).toHaveFocus()
    expect(within(tags).getAllByRole('listitem').map((t) => t.textContent)).toEqual(['a', 'novel'])
  }, T)

  it('tagSuggestionsComeFromTheLibrary', async () => {
    const store = await open(book({ tags: ['a'] }))
    store.create(book({ id: '2', title: 'Other', tags: ['sci-fi', 'a', 'old'] }))
    show(store)
    fireEvent.click(screen.getByRole('button', { name: 'Add a tag' }))

    const box = screen.getByLabelText('Tags', { selector: 'input' })
    const list = document.getElementById(box.getAttribute('list') ?? 'none')
    expect(list?.tagName).toBe('DATALIST')
    // The library's tags, without the ones this book already has.
    expect(Array.from(list!.querySelectorAll('option')).map((o) => o.getAttribute('value'))).toEqual(['old', 'sci-fi'])
  }, T)

  it('aBookNotBegunHasNoProgressToType', async () => {
    const store = await open(book({ status: 'TO_READ' }))
    const user = userEvent.setup({ delay: null })
    show(store)
    const reading = screen.getByRole('group', { name: 'Reading' })
    expect(reading).toHaveTextContent('Start date not set')
    expect(within(reading).getAllByRole('button').map((b) => b.textContent)).toEqual(['Mark as read'])
    expect(within(reading).queryByRole('textbox')).not.toBeInTheDocument()
    vi.spyOn(Date, 'now').mockReturnValue(new Date(2026, 10, 3, 12).getTime())
    await user.selectOptions(screen.getByLabelText('Status'), 'Reading')
    expect(reading).toHaveTextContent('Started on 3 Nov 2026')
    expect(within(reading).getByRole('textbox', { name: 'Page' })).toBeInTheDocument()
  }, T)

  it('lendingIsAsInTheApp', async () => {
    const store = await open()
    show(store)
    expect(screen.getByRole('button', { name: 'Lend this book' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Lent on')).not.toBeInTheDocument()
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
        book={book({ status: 'READ' })}
        onReadAgain={() => {}}
        suggest={<button type="button">Suggest to a friend</button>}
        whereItIs={<button type="button">Where it is</button>}
      />,
    )
    const inOrder = [
      screen.getByRole('button', { name: 'Read again' }),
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

  it('theLastPageAsksToMarkRead', async () => {
    const store = await open(book({ status: 'READING', pageCount: 200 }))
    vi.spyOn(Date, 'now').mockReturnValue(9_000_000)
    const user = userEvent.setup({ delay: null })
    show(store)

    await user.type(screen.getByRole('textbox', { name: 'Page' }), '200{Enter}')
    await user.click(within(screen.getByRole('dialog', { name: 'Finished?' })).getByRole('button', { name: 'Mark as read' }))

    expect(store.book('1')).toMatchObject({ status: 'READ', dateRead: 9_000_000, currentPage: 200, progressPercent: 100 })
  }, T)

  it('aCommittedFieldShowsSaved', async () => {
    const store = await open(book({ notes: 'Lent by Ana.' }))
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
    try {
      show(store)
      const box = screen.getByLabelText('Notes')
      // Nothing changed: nothing shown.
      fireEvent.change(box, { target: { value: 'Lent by Ana.' } })
      fireEvent.blur(box)
      expect(screen.queryByText('Saved')).not.toBeInTheDocument()

      fireEvent.change(box, { target: { value: 'Mine' } })
      fireEvent.blur(box)
      expect(screen.getByText('Saved').closest('[role="status"]')).not.toBeNull()
      act(() => {
        vi.advanceTimersByTime(2100)
      })
      expect(screen.queryByText('Saved')).not.toBeInTheDocument()

      // So does a tag chip.
      fireEvent.click(screen.getByRole('button', { name: 'Add a tag' }))
      fireEvent.change(screen.getByLabelText('Tags', { selector: 'input' }), { target: { value: 'b,' } })
      expect(screen.getAllByText('Saved')).toHaveLength(1)
    } finally {
      vi.useRealTimers()
    }
  }, T)

  it('holdingBackspaceRemovesOneChip', async () => {
    const store = await open(book({ tags: ['a', 'b', 'c'] }))
    show(store)
    fireEvent.click(screen.getByRole('button', { name: 'Add a tag' }))
    const box = screen.getByLabelText('Tags', { selector: 'input' })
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
    await user.click(screen.getByRole('button', { name: 'Add a tag' }))

    expect(screen.getAllByRole('button', { name: 'Remove tag a' })).toHaveLength(1)
    await user.click(screen.getByRole('button', { name: 'Remove tag a' }))
    expect(edit).toHaveBeenLastCalledWith('books', '1', { tags: ['b'] })
  }, T)

  it('theTooLongAlertClearsWhenEditing', async () => {
    const store = await open(book({ tags: ['a'] }))
    const user = userEvent.setup({ delay: null })
    show(store)
    await user.click(screen.getByRole('button', { name: 'Add a tag' }))

    const box = screen.getByLabelText('Tags', { selector: 'input' })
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
