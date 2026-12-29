import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { LibraryPage } from '../library/LibraryPage'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { UP_NEXT } from './list'

const T = 15_000
const stores: LibraryStore[] = []

function book(id: string, over: Partial<Book> = {}): Book {
  return {
    id, isbn: null, title: id, authors: `Writer of ${id}`, publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: Date.now(), dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null,
    seriesNumber: null, lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

async function show(books: Book[], upNext: string[] = []) {
  const store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  stores.push(store)
  await store.load()
  books.forEach((b) => store.create(b))
  if (upNext.length > 0) store.setPref(UP_NEXT, upNext.join('\n'))
  const onOpen = vi.fn()
  render(<ToastProvider><LibraryPage store={store} onAdd={vi.fn()} onOpen={onOpen} /></ToastProvider>)
  return { store, onOpen }
}

const section = () => screen.queryByRole('region', { name: 'Up next' })
const places = () => within(section()!).getAllByRole('listitem').map((li) => within(li).getByRole('button').getAttribute('aria-label'))
const dialog = () => screen.getByRole('dialog')
const press = (name: string, where: HTMLElement = document.body) => userEvent.click(within(where).getByRole('button', { name }))

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
  window.localStorage.clear()
  window.sessionStorage.clear()
})
afterEach(async () => {
  await Promise.all(stores.splice(0).map((s) => s.close()))
})

describe('Up next on the library page', () => {
  it('showsFivePlacesTheChosenBooksFirst', async () => {
    await show([book('Emma'), book('Solaris'), book('Dune')], ['Solaris', 'Emma'])
    expect(places()).toEqual(['Solaris', 'Emma', 'Choose a book for place 3', 'Choose a book for place 4', 'Choose a book for place 5'])
  }, T)

  it('isNotThereWithNothingToRead', async () => {
    await show([book('Read', { status: 'READ' })])
    expect(section()).toBeNull()
  }, T)

  it('offersNoEmptyPlacesWhenEveryBookIsChosen', async () => {
    await show([book('Emma')], ['Emma'])
    expect(places()).toEqual(['Emma'])
  }, T)

  it('anEmptyPlaceChoosesFromToRead', async () => {
    const { store } = await show([book('Emma'), book('Solaris'), book('Finished', { status: 'READ' })], ['Emma'])
    await press('Choose a book for place 2')
    expect(dialog()).toHaveAccessibleName('Choose from To read')
    const picks = within(within(dialog()).getByRole('list', { name: 'Your books' })).getAllByRole('button')
    expect(picks.map((p) => p.textContent)).toEqual([expect.stringContaining('Solaris')])
    await userEvent.click(picks[0])
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(store.pref(UP_NEXT)).toBe('Emma\nSolaris')
  }, T)

  it('aBookOpensWhatCanBeDoneWithIt', async () => {
    const { store, onOpen } = await show([book('Emma', { pageCount: 474 }), book('Dune')], ['Emma'])
    await press('Emma', section()!)
    expect(dialog()).toHaveAccessibleName('Emma')
    expect(dialog()).toHaveTextContent('Writer of Emma, 474 pages')
    await press("Open the book's page", dialog())
    expect(onOpen).toHaveBeenCalledWith('Emma')
    await press('Emma', section()!)
    await press('Remove from Up next', dialog())
    expect(store.pref(UP_NEXT)).toBeNull()
  }, T)

  it('startReadingMovesItToReadingNowAndUndoPutsItBack', async () => {
    const { store } = await show([book('Emma'), book('Dune')], ['Emma', 'Dune'])
    await press('Emma', section()!)
    await press('Start reading', dialog())
    expect(store.book('Emma')?.status).toBe('READING')
    expect(places()[0]).toBe('Dune')
    expect(within(screen.getByRole('region', { name: 'Reading now' })).getByRole('link', { name: 'Emma' })).toBeInTheDocument()
    await press('Undo')
    expect(places().slice(0, 2)).toEqual(['Emma', 'Dune'])
  }, T)

  it('editOrdersAndRemoves', async () => {
    const { store } = await show(['A', 'B', 'C', 'D'].map((id) => book(id)), ['A', 'B', 'C'])
    await press('Edit', section()!)
    expect(dialog()).toHaveTextContent('3 of 5 books')
    expect(within(dialog()).getByRole('button', { name: 'Move A up' })).toBeDisabled()
    expect(within(dialog()).getByRole('button', { name: 'Move C down' })).toBeDisabled()
    await press('Move B up', dialog())
    expect(store.pref(UP_NEXT)).toBe('B\nA\nC')
    // It is first now and can't go further up: the focus stays on the book.
    expect(within(dialog()).getByRole('button', { name: 'Move B down' })).toHaveFocus()
    expect(within(dialog()).getByRole('status')).toHaveTextContent('B is now 1 of 3.')
    await press('Remove A', dialog())
    expect(store.pref(UP_NEXT)).toBe('B\nC')
    expect(within(dialog()).getByRole('button', { name: 'Remove C' })).toHaveFocus()
    await press('Choose from To read', dialog())
    await userEvent.click(within(within(dialog()).getByRole('list', { name: 'Your books' })).getAllByRole('button')[1])
    // Back where it was opened.
    expect(dialog()).toHaveAccessibleName('Up next')
    expect(store.pref(UP_NEXT)).toBe('B\nC\nD')
    await press('Done', dialog())
    expect(screen.queryByRole('dialog')).toBeNull()
  }, T)

  it('fiveBooksLeaveNothingToChoose', async () => {
    const ids = ['A', 'B', 'C', 'D', 'E']
    const old = Date.now() - 400 * 86_400_000
    await show([...ids.map((id) => book(id)), book('F', { dateAdded: old })], ids)
    expect(places()).toEqual(ids)
    expect(screen.queryByRole('region', { name: 'Ideas from your shelves' })).toBeNull()
    await press('Edit', section()!)
    expect(within(dialog()).queryByRole('button', { name: 'Choose from To read' })).toBeNull()
  }, T)

  it('anIdeaIsAddedWithOnePress', async () => {
    const saga = { series: 'Hainish Cycle' }
    const { store, onOpen } = await show([book('One', { ...saga, seriesNumber: '1', status: 'READ' }), book('Two', { ...saga, seriesNumber: '2' })])
    const ideas = screen.getByRole('region', { name: 'Ideas from your shelves' })
    expect(ideas).toHaveTextContent('Next in Hainish Cycle')
    await userEvent.click(within(ideas).getByRole('link', { name: 'Two' }))
    expect(onOpen).toHaveBeenCalledWith('Two')
    await press('Add Two to Up next', ideas)
    expect(store.pref(UP_NEXT)).toBe('Two')
    expect(screen.queryByRole('region', { name: 'Ideas from your shelves' })).toBeNull()
  }, T)
})
