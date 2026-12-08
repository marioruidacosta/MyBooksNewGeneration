import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { FavouriteAuthorsPage } from './FavouriteAuthorsPage'
import { FAVOURITE_AUTHORS, favouriteAuthors } from './favouriteAuthors'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const book = (id: string, authors: string): Book => ({
  id, isbn: null, title: id, authors, publisher: null, publishedYear: null, pageCount: null, coverUrl: null, description: null,
  status: 'READ', rating: null, notes: '', dateAdded: 1, dateRead: null, dateStarted: null, currentPage: null,
  progressPercent: null, review: '', tags: [], series: null, seriesNumber: null, lentTo: null, lentOn: null, shelfId: null,
  shelfPosition: null, edition: null, translator: null, medium: null, deleted: false,
})

let store: LibraryStore
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
})
afterEach(async () => {
  await store.close()
})

describe('FavouriteAuthorsPage', () => {
  it('picksFromTheLibraryTypesANameAndRemovesOne', async () => {
    store.create(book('a', 'Afonso Cruz'))
    store.create(book('b', 'José Saramago, Afonso Cruz'))
    const user = userEvent.setup()
    render(<FavouriteAuthorsPage store={store} />)
    expect(screen.getByText(/No favourite authors yet/)).toBeTruthy()

    await user.type(screen.getByLabelText('Author'), 'sara')
    await user.click(screen.getByRole('button', { name: 'José Saramago' }))
    await user.type(screen.getByLabelText('Author'), 'Valter Hugo Mãe')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(favouriteAuthors(store)).toEqual(['José Saramago', 'Valter Hugo Mãe'])
    expect(store.pref(FAVOURITE_AUTHORS)).toBe('José Saramago\nValter Hugo Mãe')   // the app's format

    await user.type(screen.getByLabelText('Author'), 'saramago jose')
    await user.click(screen.getByRole('button', { name: 'Add' }))   // the same author, written otherwise
    await user.click(screen.getByRole('button', { name: 'Remove José Saramago' }))
    expect(favouriteAuthors(store)).toEqual(['Valter Hugo Mãe'])
  })
})
