import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ReleasesClient, type ReleaseBook } from '../releases/releasesClient'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { FavouritePublishersPage } from './FavouritePublishersPage'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const book = (id: string, publisher: string): Book => ({
  id, isbn: null, title: id, authors: 'Autor', publisher, publishedYear: null, pageCount: null, coverUrl: null, description: null,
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

const lists = () => {
  const client = new ReleasesClient(() => Promise.reject(new Error('not in tests')))
  vi.spyOn(client, 'months').mockResolvedValue([{ month: '2026-12', complete: false, total: 1 }, { month: '2026-11', complete: true, total: 1 }])
  vi.spyOn(client, 'books').mockImplementation(async (m) => [{ id: m, publisher: m === '2026-11' ? '[Tinta-da-china]' : 'Outra' } as ReleaseBook])
  return client
}

describe('FavouritePublishersPage', () => {
  it('picksAKnownOneTypesANameAndRemovesOne', async () => {
    store.create(book('a', 'Antígona'))
    const user = userEvent.setup()
    render(<FavouritePublishersPage store={store} client={lists()} />)
    expect(screen.getByRole('heading', { name: 'Favourite publishers' })).toBeTruthy()
    expect(screen.getByText("The bell tells you when New in Portugal has new books from one of them that aren't in your library.")).toBeTruthy()
    expect(screen.getByText('No favourite publishers yet. Type a name above.')).toBeTruthy()

    await user.type(screen.getByLabelText('Publisher'), 'antig')
    expect(screen.getByRole('button', { name: 'Antígona' })).toBeTruthy()
    await user.clear(screen.getByLabelText('Publisher'))
    await user.type(screen.getByLabelText('Publisher'), 'tinta da')
    await user.click(await screen.findByRole('button', { name: 'Tinta-da-china' }))
    await user.type(screen.getByLabelText('Publisher'), "Relógio D'Água")
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(store.pref('publishers.favourites')).toBe("Tinta-da-china\nRelógio D'Água")
    await user.click(screen.getByRole('button', { name: 'Remove Tinta-da-china' }))
    expect(store.pref('publishers.favourites')).toBe("Relógio D'Água")   // the app's format
  })

  it('theListsFailingLeavesTheLibrarysPublishers', async () => {
    store.create(book('a', 'Antígona'))
    const client = lists()
    vi.spyOn(client, 'months').mockRejectedValue(new Error('no network'))
    const user = userEvent.setup()
    render(<FavouritePublishersPage store={store} client={client} />)
    await user.type(screen.getByLabelText('Publisher'), 'anti')
    expect(screen.getByRole('button', { name: 'Antígona' })).toBeTruthy()
  })
})
