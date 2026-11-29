import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Found, Lookup } from '../add/lookup'
import { rowKey, type SyncApi } from '../sync/api'
import { LibraryStore } from '../sync/store'
import type { ScanDevices } from './camera'
import { ScanPage } from './ScanPage'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const DUNE = '9780441013593'
const dune: Found = { isbn: DUNE, title: 'Dune', authors: ['Frank Herbert'], publisher: null, year: null, pages: null, coverUrl: null, description: null }
const lookup: Lookup = { lookupIsbn: vi.fn(async (isbn: string) => (isbn === DUNE ? dune : null)), searchTitle: async () => [] }

/** A camera and readers that answer from lists: each barcode try takes the next code, each text reading the next text. */
function fakeDevices(opts: { codes?: (string | null)[]; texts?: string[]; refuse?: boolean } = {}) {
  const codes = [...(opts.codes ?? [])]
  const texts = [...(opts.texts ?? [])]
  const devices: ScanDevices & { stop: ReturnType<typeof vi.fn> } = {
    start: vi.fn(async () => {
      if (opts.refuse) throw new DOMException('Permission denied', 'NotAllowedError')
      return {} as MediaStream
    }),
    stop: vi.fn(),
    grab: () => document.createElement('canvas'),
    barcode: async () => ({ read: () => codes.shift() ?? null }),
    text: async () => ({ read: async () => texts.shift() ?? '', close: async () => {} }),
  }
  return devices
}

let store: LibraryStore
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  await store.close()
})

const show = (devices: ScanDevices, extra: { shelfId?: string; title?: string } = {}) =>
  render(<ScanPage store={store} lookup={lookup} devices={devices} onOpenBook={vi.fn()} onAddByHand={vi.fn()} onDone={vi.fn()} {...extra} />)

describe('the scan page', () => {
  it('aBarcodeAddsTheBook', async () => {
    show(fakeDevices({ codes: [DUNE] }))
    const list = await screen.findByRole('list', { name: 'Scanned books' })
    expect(await within(list).findByText('Dune')).toBeInTheDocument()
    expect(within(list).getByText('Added to To read')).toBeInTheDocument()
    expect(store.books().find((b) => b.isbn === DUNE)?.title).toBe('Dune')
  })

  it('aPriceCodeIsIgnoredQuietly', async () => {
    show(fakeDevices({ codes: ['51299', '5601234567890'] }))
    await act(() => new Promise((r) => setTimeout(r, 500)))
    expect(screen.queryAllByRole('listitem')).toHaveLength(0)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('aPrintedIsbnShowsAddFirst', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ texts: ['ISBN 978-0-441-01359-3'] }))
    const row = await screen.findByText('Read from the printed ISBN')
    expect(store.books()).toHaveLength(0)
    await user.click(within(row.closest('li') as HTMLElement).getByRole('button', { name: 'Add' }))
    expect(await screen.findByText('Added to To read')).toBeInTheDocument()
  })

  it('theSameBookInViewIsListedOnce', async () => {
    show(fakeDevices({ codes: [DUNE, DUNE, DUNE, DUNE] }))
    await screen.findByText('Dune')
    await act(() => new Promise((r) => setTimeout(r, 700)))
    expect(screen.getAllByRole('listitem')).toHaveLength(1)
  })

  it('noCameraSaysSoAndTheKeypadStillWorks', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ refuse: true }))
    expect(await screen.findByRole('alert')).toHaveTextContent("The camera isn't available")
    await user.click(screen.getByRole('button', { name: 'Enter ISBN manually' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '0441013593') await user.click(within(pad).getByRole('button', { name: d }))
    await user.click(within(pad).getByRole('button', { name: 'Look up' }))
    expect(await screen.findByText('Dune')).toBeInTheDocument()
  })

  it('leavingThePageStopsTheCamera', async () => {
    const devices = fakeDevices()
    const page = show(devices)
    await waitFor(() => expect(devices.start).toHaveBeenCalled())
    // The app goes to the background: the camera stops, and starts again on return.
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => true })
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    expect(devices.stop).toHaveBeenCalledTimes(1)
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => false })
    act(() => document.dispatchEvent(new Event('visibilitychange')))
    await waitFor(() => expect(devices.start).toHaveBeenCalledTimes(2))
    page.unmount()
    expect(devices.stop).toHaveBeenCalledTimes(2)
  })

  it('onAShelfTheTitleNamesTheShelfAndBooksGoOnIt', async () => {
    show(fakeDevices({ codes: [DUNE] }), { shelfId: 's1', title: 'Shelf A1' })
    expect(screen.getByRole('heading', { name: 'Scan onto Shelf A1' })).toBeInTheDocument()
    expect(await screen.findByText('Dune')).toBeInTheDocument()
    await waitFor(() => expect(store.books().find((b) => b.isbn === DUNE)?.shelfId).toBe('s1'))
  })
})
