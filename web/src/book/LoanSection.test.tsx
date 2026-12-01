import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useSyncExternalStore } from 'react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { LoanSection } from './LoanSection'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const NOW = new Date(2026, 11, 1, 15, 30).getTime()

function book(over: Partial<Book> = {}): Book {
  return {
    id: 'b1', isbn: null, title: 'Emma', authors: 'Jane Austen', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}

let store: LibraryStore
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
})
afterEach(() => store.close())

function Live() {
  const b = useSyncExternalStore(store.subscribe, () => store.book('b1'))
  return b ? <LoanSection store={store} book={b} now={() => NOW} /> : null
}
const show = (over: Partial<Book> = {}) => {
  store.create(book(over))
  render(<Live />)
}

describe('lending a book (as in the app)', () => {
  it('lendAsksForAPersonAndTheDayIsToday', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    const dialog = screen.getByRole('dialog', { name: 'Lend this book' })
    const lend = within(dialog).getByRole('button', { name: 'Lend' })
    expect(lend).toBeDisabled()
    expect(within(dialog).getByLabelText('On')).toHaveValue('01/12/2026')
    await user.type(within(dialog).getByLabelText('Lent to'), '   ')
    expect(lend).toBeDisabled()
    await user.type(within(dialog).getByLabelText('Lent to'), 'Ana ')
    await user.click(lend)
    expect(store.book('b1')).toMatchObject({ lentTo: 'Ana', lentOn: NOW })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Lent to Ana since 1 Dec 2026')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Lend this book' })).not.toBeInTheDocument()
  })

  it('anotherDayCanBeChosen', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.type(screen.getByLabelText('Lent to'), 'Ana')
    await user.clear(screen.getByLabelText('On'))
    await user.type(screen.getByLabelText('On'), '03/11/2026')
    await user.click(screen.getByRole('button', { name: 'Lend' }))
    expect(store.book('b1')?.lentOn).toBe(new Date(2026, 10, 3).getTime())
  })

  it('enterInTheDayLendsOnTheDayTyped', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.type(screen.getByLabelText('Lent to'), 'Ana')
    await user.clear(screen.getByLabelText('On'))
    await user.type(screen.getByLabelText('On'), '01/11/2026{Enter}')
    expect(store.book('b1')).toMatchObject({ lentTo: 'Ana', lentOn: new Date(2026, 10, 1).getTime() })
  })

  it('aDayThatIsNotOneDoesNotLend', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.type(screen.getByLabelText('Lent to'), 'Ana')
    await user.clear(screen.getByLabelText('On'))
    await user.type(screen.getByLabelText('On'), '31/02/2026{Enter}')
    expect(store.book('b1')?.lentTo).toBeNull()
    expect(screen.getByRole('alert')).toHaveTextContent('Type a date as dd/mm/yyyy')
    await user.clear(screen.getByLabelText('On'))
    await user.type(screen.getByLabelText('On'), '32/01/2026')
    await user.click(screen.getByRole('button', { name: 'Lend' }))
    expect(store.book('b1')?.lentTo).toBeNull()
    // Seen: the day shown (as it was) is the one lent on.
    await user.click(screen.getByRole('button', { name: 'Lend' }))
    expect(store.book('b1')).toMatchObject({ lentTo: 'Ana', lentOn: NOW })
  })

  it('anEmptiedDayStaysAsItWas', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.type(screen.getByLabelText('Lent to'), 'Ana')
    await user.clear(screen.getByLabelText('On'))
    await user.click(screen.getByRole('button', { name: 'Lend' }))
    expect(store.book('b1')?.lentOn).toBe(NOW)
  })

  it('aLongNameIsCut', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.click(screen.getByLabelText('Lent to'))
    await user.paste('a'.repeat(150))
    await user.click(screen.getByRole('button', { name: 'Lend' }))
    expect(store.book('b1')?.lentTo).toHaveLength(100)
  })

  it('enterLendsAndCancelDoesNot', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(store.book('b1')?.lentTo).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Lend this book' }))
    await user.type(screen.getByLabelText('Lent to'), 'Ana{Enter}')
    expect(store.book('b1')?.lentTo).toBe('Ana')
  })

  it('returnedClearsWhoAndWhen', async () => {
    const user = userEvent.setup()
    show({ lentTo: 'Ana', lentOn: NOW })
    await user.click(screen.getByRole('button', { name: 'Returned' }))
    expect(store.book('b1')).toMatchObject({ lentTo: null, lentOn: null })
    expect(screen.getByRole('button', { name: 'Lend this book' })).toBeInTheDocument()
  })

  it('withNoDateThereIsNoSince', () => {
    show({ lentTo: 'Ana' })
    expect(screen.getByText('Lent to Ana')).toBeInTheDocument()
  })

  it('aToBuyBookCantBeLentButOneOutCanComeBack', () => {
    show({ status: 'WISHLIST' })
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    act(() => store.edit('books', 'b1', { lent_to: 'Ana' }))
    expect(screen.getByRole('button', { name: 'Returned' })).toBeInTheDocument()
  })
})
