import 'fake-indexeddb/auto'
import { act, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { BookPage } from '../book/BookPage'
import type { CoverStorage } from '../covers/storage'
import { rowKey, type SyncApi } from '../sync/api'
import { rowToBook } from '../sync/codec'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { PHONE_QUERY } from '../ui/usePhone'
import { readingsOf } from './keep'
import { READINGS_PREFIX, type Reading } from './readings'

const T = 15_000
const sync: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const storage: CoverStorage = {
  from: () => ({ upload: async () => ({ error: null }), createSignedUrls: async () => ({ data: [], error: null }) }),
}
const day = (y: number, m: number, d: number) => new Date(y, m - 1, d).getTime()
const first: Reading = { started: null, finished: day(2024, 3, 12) }
const second: Reading = { started: day(2026, 12, 5), finished: day(2026, 12, 27) }

let store: LibraryStore
let n = 0
async function show(over: Partial<Book>, earlier: Reading[] = []) {
  store = new LibraryStore({ api: sync, owner: `readings-${String(n++)}`, pollMs: 0, retryDelays: [60_000] })
  await store.load()
  store.create({ ...rowToBook({ table: 'books', id: '1', fields: { title: 'Dune' }, times: {} }), pageCount: 288, ...over })
  if (earlier.length > 0) store.setPref(`${READINGS_PREFIX}1`, JSON.stringify(earlier))
  render(
    <ToastProvider>
      <BookPage store={store} owner="u1" id="1" storage={storage} onBack={() => {}} coverSources={{ readerCover: async () => null, catalogueCover: async () => null }} />
    </ToastProvider>,
  )
  return userEvent.setup({ delay: null })
}
const read = { status: 'READ', dateStarted: second.started, dateRead: second.finished, currentPage: 288, progressPercent: 100 } as const
const again = { status: 'READING', dateStarted: day(2027, 2, 14), currentPage: 52, progressPercent: 18 } as const
const header = () => document.querySelector('.book-hero') as HTMLElement
const rows = () => within(screen.getByRole('region', { name: 'Readings' })).getAllByRole('listitem').map((li) => (li.textContent ?? '').replace(/(Change|Stop)$/, ''))
const own = () => ({ started: store.book('1')?.dateStarted ?? null, finished: store.book('1')?.dateRead ?? null })

afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

// The app's ReadingsUiTest.
describe('the readings of a book', () => {
  it('aBookReadTwiceSaysSoAndListsBoth', async () => {
    await show(read, [first])
    expect(header()).toHaveTextContent('Read twice')
    expect(header()).toHaveTextContent('March 2024, December 2026')
    expect(rows()).toEqual(['Finished 27 Dec 2026Started 5 Dec 2026, 22 days', 'Finished 12 Mar 2024Start date not known'])
    // Its dates are here, so there is no second place to change them.
    expect(screen.queryByRole('group', { name: 'Reading' })).not.toBeInTheDocument()
  }, T)

  it('aBookReadOnceListsItAndSaysNothingAbove', async () => {
    await show(read)
    expect(header()).not.toHaveTextContent('Read once')
    expect(rows()).toEqual(['Finished 27 Dec 2026Started 5 Dec 2026, 22 days'])
  }, T)

  it('readAgainKeepsTheReadingAndStopPutsItBack', async () => {
    const user = await show(read, [first])
    await user.click(screen.getByRole('button', { name: 'Read again' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(store.book('1')).toMatchObject({ status: 'READING', dateRead: null, currentPage: null, progressPercent: 0 })
    expect(header()).toHaveTextContent('Reading for the 3rd time')
    expect(rows()).toHaveLength(3)
    expect(rows()[0]).toMatch(/^NowStarted /)
    expect(rows().slice(1)).toEqual(['Finished 27 Dec 2026', 'Finished 12 Mar 2024'])
    expect(screen.getByText('Stop puts the book back in Read, with its earlier readings as they were.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Stop reading it again' }))
    expect(store.book('1')).toMatchObject(read)
    expect(readingsOf(store, '1')).toEqual([first])
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  }, T)

  it('whileReadAgainTheProgressIsAboveAndNotTwice', async () => {
    await show(again, [second, first])
    expect(within(header()).getByRole('progressbar', { name: 'Dune progress' })).toHaveAttribute('aria-valuenow', '18')
    expect(header()).toHaveTextContent('Page 52 of 288')
    expect(screen.getAllByRole('progressbar')).toHaveLength(1)
    expect(screen.getByRole('group', { name: 'Reading' })).toBeInTheDocument()
  }, T)

  it('changesTheDaysOfAReading', async () => {
    const user = await show(read, [first])
    await user.click(screen.getByRole('button', { name: 'Change: Finished 27 Dec 2026' }))
    const sheet = screen.getByRole('dialog', { name: 'Change this reading' })
    const started = within(sheet).getByLabelText('Started')
    const finished = within(sheet).getByLabelText('Finished')
    expect(started).toHaveValue('2026-12-05')
    expect(finished).toHaveValue('2026-12-27')
    fireEvent.change(finished, { target: { value: '2026-12-01' } })
    expect(within(sheet).getByRole('alert')).toHaveTextContent("It can't be finished before it was started")
    expect(within(sheet).getByRole('button', { name: 'Save' })).toBeDisabled()
    await user.click(within(sheet).getByRole('button', { name: 'Remove date' }))
    expect(started).toHaveValue('')
    await user.click(within(sheet).getByRole('button', { name: 'Save' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(own()).toEqual({ started: null, finished: day(2026, 12, 1) })
    expect(readingsOf(store, '1')).toEqual([first])
  }, T)

  /** A day left as it was keeps its hour too: nothing is written. */
  it('savingADayAsItWasChangesNothing', async () => {
    const at = second.finished! + 45_296_000
    const user = await show({ ...read, dateRead: at })
    const edit = vi.spyOn(store, 'edit')
    await user.click(screen.getByRole('button', { name: 'Change: Finished 27 Dec 2026' }))
    // The only reading of a Read book can't go.
    expect(screen.queryByRole('button', { name: 'Delete this reading' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(edit).not.toHaveBeenCalled()
    expect(own().finished).toBe(at)
  }, T)

  it('aDeletedReadingComesBackWithUndo', async () => {
    const user = await show(read, [first])
    await user.click(screen.getByRole('button', { name: 'Change: Finished 27 Dec 2026' }))
    await user.click(screen.getByRole('button', { name: 'Delete this reading' }))
    expect(own()).toEqual(first)
    expect(rows()).toHaveLength(1)
    expect(screen.getByText('Reading deleted')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(own()).toEqual(second)
    expect(readingsOf(store, '1')).toEqual([first])
  }, T)

  it('addsAnEarlierReadingAlsoWithoutADay', async () => {
    const user = await show({ status: 'READING', dateStarted: day(2027, 2, 14) })
    expect(screen.queryByRole('region', { name: 'Readings' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add an earlier reading' }))
    const sheet = screen.getByRole('dialog', { name: 'Add an earlier reading' })
    expect(sheet).toHaveTextContent("Without this day it counts as a time read, but toward no year's challenge.")
    expect(within(sheet).queryByRole('button', { name: 'Delete this reading' })).not.toBeInTheDocument()
    await user.click(within(sheet).getByRole('button', { name: 'Save' }))
    expect(readingsOf(store, '1')).toEqual([{ started: null, finished: null }])
    expect(header()).toHaveTextContent('Reading for the 2nd time')
    expect(rows()[1]).toBe('Finish date not known')
    act(() => store.edit('books', '1', { status: 'TO_READ', date_started: null }))
    expect(header()).toHaveTextContent('Read once')
    expect(rows()).toEqual(['Finish date not knownStart date not known'])
  }, T)

  it('aBookNeverReadHasNone', async () => {
    await show({ status: 'TO_READ' })
    expect(screen.queryByRole('region', { name: 'Readings' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add an earlier reading' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Read again' })).not.toBeInTheDocument()
  }, T)

  /** Right below the cover and the status, as in the app. */
  it('onAPhoneTheyComeBeforeTheSummary', async () => {
    window.matchMedia = ((q: string) => ({ matches: q === PHONE_QUERY, media: q, addEventListener() {}, removeEventListener() {} })) as unknown as typeof window.matchMedia
    try {
      await show(read)
      const summary = screen.getByRole('complementary', { name: 'At a glance' })
      expect(screen.getByRole('region', { name: 'Readings' }).compareDocumentPosition(summary) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    } finally {
      // @ts-expect-error jsdom has no matchMedia.
      delete window.matchMedia
    }
  }, T)
})
