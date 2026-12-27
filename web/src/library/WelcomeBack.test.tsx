import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { isAway, LAST_USED_KEY, markUsed } from '../auth/idle'
import { rowKey, SyncError, type SyncApi } from '../sync/api'
import type { Book, SyncRow } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { clearMedia } from '../test-media'
import { dayFieldText } from '../text/dates'
import { dayText } from '../book/parse'
import { ToastProvider } from '../ui/Toast'
import { LibraryPage } from './LibraryPage'

const T = 10_000
const DAY = 86_400_000
const stores: LibraryStore[] = []

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: `Book ${id}`, authors: 'Author', publisher: null, publishedYear: null, pageCount: 780,
    coverUrl: null, description: null, status: 'READING', rating: null, notes: '', dateAdded: 7, dateRead: null,
    dateStarted: null, currentPage: 412, progressPercent: 52, review: '', tags: [], series: null,
    seriesNumber: null, lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

/** A library whose books were last touched [ago] days ago; [pull] is what the cloud answers. */
async function open(books: Book[], ago = 20, pull: SyncApi['pull'] = async () => ({ rows: [], last: 0 })) {
  let back = ago * DAY
  const api: SyncApi = {
    pull,
    push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
    onPing: () => () => {},
  }
  const store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0, now: () => Date.now() - back })
  stores.push(store)
  await store.load()
  books.forEach((b) => store.create(b))
  back = 0
  return store
}

const show = (store: LibraryStore) => render(<ToastProvider><LibraryPage store={store} onAdd={vi.fn()} onOpen={vi.fn()} /></ToastProvider>)
const card = () => screen.queryByRole('region', { name: /^Still reading/ })
const press = (name: string) => userEvent.click(screen.getByRole('button', { name }))

/** Away for [days] and back now. */
function comeBack(days: number) {
  markUsed(Date.now() - days * DAY)
  markUsed()
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
  window.localStorage.clear()
  window.sessionStorage.clear()
})
afterEach(async () => {
  clearMedia()
  await Promise.all(stores.splice(0).map((s) => s.close()))
})

describe('after a break', () => {
  it('homeAsksAboutTheBookLastBeingRead', async () => {
    comeBack(20)
    show(await open([book('a', { title: 'Ulysses' })]))
    const asked = card()
    expect(asked).toHaveAccessibleName('Still reading Ulysses?')
    expect(asked).toHaveTextContent(/Page 412 of 780, last updated on \d+ \w+( \d{4})?\./)
    expect(within(asked!).getAllByRole('button').map((b) => b.textContent)).toEqual(['Still reading', 'Finished', 'Stopped'])
  }, T)

  it('nothingIsAskedAfterAShorterTime', async () => {
    comeBack(10)
    show(await open([book('a')]))
    expect(card()).toBeNull()
  }, T)

  it('norWhenTheBookMovedOnOnAnotherDevice', async () => {
    comeBack(20)
    show(await open([book('a')], 3))
    expect(card()).toBeNull()
    // Not a break from reading: it doesn't come up later either.
    expect(isAway()).toBe(false)
  }, T)

  it('itWaitsToHearWhatTheOtherDevicesDid', async () => {
    comeBack(20)
    // The first visit's books are kept here; the second hears late that the phone finished one.
    const first = await open([book('a')])
    await first.idle()
    await first.close()
    let answer: (v: { rows: SyncRow[]; last: number }) => void = () => {}
    const cloud = new Promise<{ rows: SyncRow[]; last: number }>((r) => { answer = r })
    const store = new LibraryStore({ api: { pull: () => cloud, push: async () => ({ applied: [], rejected: [] }), onPing: () => () => {} }, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
    stores.push(store)
    await store.load()
    show(store)
    expect(store.books()).toHaveLength(1)
    expect(card()).toBeNull()
    await act(async () => {
      answer({ rows: [], last: 0 })
      await store.idle()
    })
    expect(card()).not.toBeNull()
  }, T)

  it('offlineItAsksWithWhatIsHere', async () => {
    comeBack(20)
    show(await open([book('a')], 20, async () => { throw new SyncError('offline', 'no network') }))
    expect(card()).not.toBeNull()
  }, T)

  it('stillReadingAsksForThePage', async () => {
    comeBack(20)
    const store = await open([book('a', { title: 'Ulysses' })])
    show(store)
    await press('Still reading')
    const sheet = screen.getByRole('dialog', { name: 'Ulysses' })
    expect(sheet).toHaveTextContent('Page 412 of 780')
    const page = within(sheet).getByLabelText('Page now')
    expect(page).toHaveValue(412)
    await userEvent.clear(page)
    await press('Save')
    expect(within(sheet).getByRole('alert')).toHaveTextContent('Type a page number')
    await userEvent.type(page, '430')
    await press('Save')
    expect(store.book('a')).toMatchObject({ status: 'READING', currentPage: 430, progressPercent: 55 })
    expect(card()).toBeNull()
    expect(isAway()).toBe(false)
  }, T)

  it('noChangeClosesItToo', async () => {
    comeBack(20)
    const store = await open([book('a', { pageCount: null, currentPage: null, progressPercent: 40 })])
    show(store)
    await press('Still reading')
    expect(screen.getByLabelText('Percent now')).toHaveValue(40)
    await press('No change')
    expect(store.book('a')).toMatchObject({ progressPercent: 40 })
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(card()).toBeNull()
  }, T)

  it('closingTheSheetIsNoAnswer', async () => {
    comeBack(20)
    show(await open([book('a')]))
    await press('Still reading')
    await userEvent.keyboard('{Escape}')
    expect(card()).not.toBeNull()
    expect(isAway()).toBe(true)
  }, T)

  it('theLastPageAsksWhetherItIsFinished', async () => {
    comeBack(20)
    show(await open([book('a')]))
    await press('Still reading')
    const page = screen.getByLabelText('Page now')
    await userEvent.clear(page)
    await userEvent.type(page, '780')
    await press('Save')
    expect(screen.getByRole('dialog', { name: 'Finished?' })).toBeInTheDocument()
  }, T)

  it('finishedAsksWhen', async () => {
    comeBack(20)
    const store = await open([book('a', { title: 'Ulysses' })])
    show(store)
    await press('Finished')
    const sheet = screen.getByRole('dialog', { name: 'When did you finish Ulysses?' })
    expect(within(sheet).getByRole('button', { name: 'Today' })).toHaveAttribute('aria-pressed', 'true')
    await userEvent.click(within(sheet).getByRole('button', { name: 'Finished' }))
    expect(store.book('a')).toMatchObject({ status: 'READ', progressPercent: 100 })
    expect(dayFieldText(store.book('a')!.dateRead)).toBe(dayFieldText(Date.now()))
    expect(screen.getByRole('dialog', { name: 'Finished!' })).toBeInTheDocument()
    expect(card()).toBeNull()
  }, T)

  it('finishedOnAnotherDay', async () => {
    comeBack(20)
    const store = await open([book('a')])
    show(store)
    await press('Finished')
    const sheet = screen.getByRole('dialog', { name: /^When did you finish/ })
    await press('Another day')
    const finished = within(sheet).getByRole('button', { name: 'Finished' })
    await userEvent.click(finished)
    expect(within(sheet).getByRole('alert')).toHaveTextContent('Choose the day, or "Don\'t know".')
    fireEvent.change(within(sheet).getByLabelText('Finished on'), { target: { value: dayText(Date.now() + 2 * DAY) } })
    await userEvent.click(finished)
    expect(within(sheet).getByRole('alert')).toHaveTextContent('That day is still to come.')
    const day = Date.now() - 5 * DAY
    fireEvent.change(within(sheet).getByLabelText('Finished on'), { target: { value: dayText(day) } })
    await userEvent.click(finished)
    expect(dayFieldText(store.book('a')!.dateRead)).toBe(dayFieldText(day))
  }, T)

  it('finishedOnADayNotKnown', async () => {
    comeBack(20)
    const store = await open([book('a')])
    show(store)
    await press('Finished')
    await press("Don't know")
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Finished' }))
    expect(store.book('a')).toMatchObject({ status: 'READ', dateRead: null })
    // It counts toward no year, so none is named.
    expect(screen.getByRole('dialog', { name: 'Finished!' })).not.toHaveTextContent(/books? in \d{4}/)
  }, T)

  it('stoppedMovesItWithUndo', async () => {
    comeBack(20)
    const store = await open([book('a')])
    show(store)
    await press('Stopped')
    expect(store.book('a')).toMatchObject({ status: 'DID_NOT_FINISH', currentPage: 412 })
    expect(card()).toBeNull()
    await press('Undo')
    expect(store.book('a')).toMatchObject({ status: 'READING', currentPage: 412 })
    expect(card()).toBeNull()
  }, T)

  it('updatingTheBookElsewhereOnThePageAnswersIt', async () => {
    comeBack(20)
    const store = await open([book('a')])
    show(store)
    act(() => store.edit('books', 'a', { current_page: 420 }))
    expect(card()).toBeNull()
    expect(isAway()).toBe(false)
  }, T)

  it('aTabLeftOpenAsksWhenItIsUsedAgain', async () => {
    markUsed(Date.now() - 20 * DAY)
    show(await open([book('a')]))
    expect(card()).toBeNull()
    act(() => markUsed())
    expect(card()).not.toBeNull()
    expect(window.localStorage.getItem(LAST_USED_KEY)).not.toBeNull()
  }, T)
})
