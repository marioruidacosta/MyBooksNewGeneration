import 'fake-indexeddb/auto'
import { fireEvent, render, screen, within } from '@testing-library/react'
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
const section = () => screen.getByRole('group', { name: 'Reading' })
const summary = () => screen.getByRole('complementary', { name: 'At a glance' })
/** The days in the list: started, finished. */
const rows = (name = 'Earlier readings') =>
  within(within(section()).getByRole('table', { name })).getAllByRole('row').slice(1)
    .map((row) => within(row).getAllByRole('cell').slice(0, 2).map((cell) => cell.textContent))
const own = () => ({ started: store.book('1')?.dateStarted ?? null, finished: store.book('1')?.dateRead ?? null })

afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

// The app's ReadingsUiTest.
describe('the readings of a book', () => {
  it('aReadBookShowsOnlyItsReadings', async () => {
    await show(read, [first])
    expect(rows('Readings')).toEqual([['5 Dec 2026', '27 Dec 2026'], ['Not set', '12 Mar 2024']])
    expect(within(section()).getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['Started', 'Finished', ''])
    expect(within(section()).getAllByRole('button').map((b) => b.textContent)).toEqual(['Change', 'Change', 'Add an earlier reading'])
    expect(within(section()).queryByRole('textbox')).not.toBeInTheDocument()
    expect(within(section()).queryByText('Earlier readings')).not.toBeInTheDocument()
    // Its days are there and nowhere else, and nothing about them under its title.
    expect(summary()).not.toHaveTextContent('Finished')
    expect(document.querySelector('.book-hero')).not.toHaveTextContent('Read twice')
    expect(screen.queryByRole('heading', { name: 'Readings' })).not.toBeInTheDocument()
  }, T)

  it('aBookReadOnceListsIt', async () => {
    await show(read)
    expect(rows('Readings')).toEqual([['5 Dec 2026', '27 Dec 2026']])
  }, T)

  it('readAgainIsInAtAGlanceAndCanBeUndone', async () => {
    const user = await show(read, [first])
    expect(within(section()).queryByRole('button', { name: 'Read again' })).not.toBeInTheDocument()
    await user.click(within(summary()).getByRole('button', { name: 'Read again' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(store.book('1')).toMatchObject({ status: 'READING', dateRead: null, currentPage: null, progressPercent: 0 })
    expect(rows()).toEqual([['5 Dec 2026', '27 Dec 2026'], ['Not set', '12 Mar 2024']])
    expect(screen.queryByRole('button', { name: 'Read again' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(store.book('1')).toMatchObject(read)
    expect(readingsOf(store, '1')).toEqual([first])
  }, T)

  /** Everything as for a book read for the first time, and then the readings before. */
  it.each([['READING', 'Started on 14 Feb 2027'], ['TO_READ', 'Start date not set'], ['WISHLIST', 'Start date not set'], ['DID_NOT_FINISH', 'Started on 14 Feb 2027']] as const)(
    'theEarlierReadingsFollowWhatASection_%s_has', async (status, started) => {
      const begun = status === 'READING' || status === 'DID_NOT_FINISH'
      await show({ ...(begun ? again : {}), status }, [second, first])
      expect(section()).toHaveTextContent(started)
      const done = within(section()).getByRole('button', { name: 'Mark as read' })
      expect(within(section()).queryAllByRole('button', { name: 'Update' })).toHaveLength(begun ? 1 : 0)
      const table = within(section()).getByRole('table', { name: 'Earlier readings' })
      const add = within(section()).getByRole('button', { name: 'Add an earlier reading' })
      expect(done.compareDocumentPosition(table) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(table.compareDocumentPosition(add) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(rows()).toEqual([['5 Dec 2026', '27 Dec 2026'], ['Not set', '12 Mar 2024']])
    }, T)

  it('whileReadAgainTheProgressIsInReadingOnly', async () => {
    await show(again, [second, first])
    expect(screen.getAllByRole('progressbar')).toHaveLength(1)
    expect(within(section()).getByRole('progressbar', { name: 'Dune progress' })).toHaveAttribute('aria-valuenow', '18')
    expect(section()).toHaveTextContent('Page 52 of 288 · 18%')
    expect(summary()).not.toHaveTextContent('14 Feb 2027')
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
    expect(rows('Readings')).toHaveLength(1)
    expect(screen.getByText('Reading deleted')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Undo' }))
    expect(own()).toEqual(second)
    expect(readingsOf(store, '1')).toEqual([first])
  }, T)

  it('addsAnEarlierReadingAlsoWithoutItsDays', async () => {
    const user = await show(read)
    await user.click(screen.getByRole('button', { name: 'Add an earlier reading' }))
    const sheet = screen.getByRole('dialog', { name: 'Add an earlier reading' })
    expect(sheet).toHaveTextContent("Without this day it counts as a time read, but toward no year's challenge.")
    expect(within(sheet).queryByRole('button', { name: 'Delete this reading' })).not.toBeInTheDocument()
    await user.click(within(sheet).getByRole('button', { name: 'Save' }))
    expect(readingsOf(store, '1')).toEqual([{ started: null, finished: null }])
    expect(rows('Readings')).toEqual([['5 Dec 2026', '27 Dec 2026'], ['Not set', 'Not set']])
    expect(screen.getByRole('button', { name: 'Change: finish date not set' })).toBeInTheDocument()
  }, T)

  it.each(['READING', 'TO_READ', 'WISHLIST', 'DID_NOT_FINISH'] as const)('aBookNeverRead_%s_hasNoList', async (status) => {
    await show({ status })
    expect(section()).toHaveTextContent('Mark as read')
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.queryByText('Earlier readings')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Read again' })).not.toBeInTheDocument()
  }, T)

  /** Begun, so it may have been read before: only the button, and the list from the first reading added. */
  it.each(['READING', 'DID_NOT_FINISH'] as const)('aBookBegunForTheFirstTime_%s_canGetAnEarlierReading', async (status) => {
    const user = await show({ ...again, status })
    const buttons = within(section()).getAllByRole('button').map((b) => b.textContent)
    expect(buttons.slice(-2)).toEqual(['Mark as read', 'Add an earlier reading'])
    await user.click(within(section()).getByRole('button', { name: 'Add an earlier reading' }))
    const sheet = screen.getByRole('dialog', { name: 'Add an earlier reading' })
    fireEvent.change(within(sheet).getByLabelText('Finished'), { target: { value: '2024-03-12' } })
    await user.click(within(sheet).getByRole('button', { name: 'Save' }))
    expect(rows()).toEqual([['Not set', '12 Mar 2024']])
    expect(store.book('1')).toMatchObject({ ...again, status, dateRead: null })
    // The last one deleted leaves the button.
    await user.click(screen.getByRole('button', { name: 'Change: Finished 12 Mar 2024' }))
    await user.click(screen.getByRole('button', { name: 'Delete this reading' }))
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(within(section()).getByRole('button', { name: 'Add an earlier reading' })).toBeInTheDocument()
  }, T)

  it.each(['TO_READ', 'WISHLIST'] as const)('aBookNotBegun_%s_hasNoButtonForOne', async (status) => {
    await show({ status })
    expect(screen.queryByRole('button', { name: 'Add an earlier reading' })).not.toBeInTheDocument()
  }, T)

  it('onAPhoneItIsWhereItIsOnAComputer', async () => {
    window.matchMedia = ((q: string) => ({ matches: q === PHONE_QUERY, media: q, addEventListener() {}, removeEventListener() {} })) as unknown as typeof window.matchMedia
    try {
      await show(read)
      expect(summary().compareDocumentPosition(section()) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
      expect(section().parentElement).toHaveClass('book-main')
    } finally {
      // @ts-expect-error jsdom has no matchMedia.
      delete window.matchMedia
    }
  }, T)
})
