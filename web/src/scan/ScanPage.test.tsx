import 'fake-indexeddb/auto'
import { addBook } from '../add/addBook'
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
const catalogue: Found[] = []
const lookup: Lookup = { lookupIsbn: vi.fn(async (isbn: string) => (isbn === DUNE ? dune : null)), searchTitle: async () => catalogue }
const PRIMO_LINES = [
  { text: 'O PRIMO', height: 90 },
  { text: 'BASÍLIO', height: 88 },
  { text: 'Eça de Queirós', height: 30 },
]

/** A camera and readers that answer from lists: each barcode try takes the next code, each text reading the next text. */
function fakeDevices(opts: { codes?: (string | null)[]; texts?: string[]; refuse?: boolean } = {}) {
  const codes = [...(opts.codes ?? [])]
  const texts = [...(opts.texts ?? [])]
  const devices: ScanDevices & { stop: ReturnType<typeof vi.fn> } = {
    coverText: async () => ({ read: async () => PRIMO_LINES, close: async () => {} }),
    photo: async () => new Blob(['jpeg'], { type: 'image/jpeg' }),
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
  catalogue.length = 0
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  await store.close()
})

const upload = vi.fn(async (id: string) => store.edit('books', id, { cover_url: 'photo' }))
const show = (devices: ScanDevices, extra: { shelfId?: string; title?: string } = {}) =>
  render(<ScanPage store={store} lookup={lookup} devices={devices} upload={upload} onOpenBook={vi.fn()} onDone={vi.fn()} {...extra} />)

async function addFromTheCover(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole('button', { name: 'Cover' }))
  await user.click(await screen.findByRole('button', { name: 'Take photo' }))
  expect(await screen.findByRole('textbox', { name: 'Title' })).toHaveValue('O Primo Basílio')
  expect(screen.getByRole('textbox', { name: 'Author' })).toHaveValue('Eça de Queirós')
  await user.click(screen.getByRole('button', { name: 'To read' }))
  expect(await screen.findByText('Added to To read, with the cover photo')).toBeInTheDocument()
}

describe('the scan page', () => {
  it('aBarcodeShowsTheBookAndAddWaitsForTheReader', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }))
    const list = await screen.findByRole('list', { name: 'Scanned books' })
    const row = (await within(list).findByText('Dune')).closest('li') as HTMLElement
    expect(within(row).getByText('Not in your library')).toBeInTheDocument()
    expect(store.books()).toHaveLength(0)
    await user.click(within(row).getByRole('button', { name: 'To read' }))
    expect(await within(list).findByText('Added to To read')).toBeInTheDocument()
    expect(store.books().find((b) => b.isbn === DUNE)?.title).toBe('Dune')
  })

  it('eachBookIsAddedToTheShelfChosenOnItsRow', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }))
    // No choice at the top of the page, and no scanner details.
    expect(screen.queryByText('Add the books to')).not.toBeInTheDocument()
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Scanner details' })).not.toBeInTheDocument()
    const row = (await screen.findByText('Dune')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'To buy' }))
    expect(await within(row).findByText('Added to To buy')).toBeInTheDocument()
    expect(store.books().find((b) => b.isbn === DUNE)?.status).toBe('WISHLIST')
  })

  it('aBookAlreadyReadIsAddedToReadWithNoReadDate', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }))
    const row = (await screen.findByText('Dune')).closest('li') as HTMLElement
    // The same choices in the same order as Android and as adding by hand.
    expect(within(within(row).getByRole('group', { name: 'Add to' })).getAllByRole('button').map((b) => b.textContent))
      .toEqual(['To read', 'To buy', 'Read', 'Skip'])
    await user.click(within(row).getByRole('button', { name: 'Read' }))
    expect(await within(row).findByText('Added to Read')).toBeInTheDocument()
    expect(store.books().find((b) => b.isbn === DUNE)).toMatchObject({ status: 'READ', dateRead: null })
  })

  it('skipLeavesAScannedBookOut', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }))
    const row = (await screen.findByText('Dune')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'Skip' }))
    expect(await within(row).findByText('Not added')).toBeInTheDocument()
    expect(store.books()).toHaveLength(0)
  })

  it('aReadFlashesTheFrame', async () => {
    const { container } = show(fakeDevices({ codes: [DUNE] }))
    await screen.findByText('Dune')
    expect(container.querySelector('.scan-frame--read')).not.toBeNull()
  })

  it('aPriceCodeIsIgnoredQuietly', async () => {
    show(fakeDevices({ codes: ['51299', '5601234567890'] }))
    await act(() => new Promise((r) => setTimeout(r, 500)))
    expect(screen.queryAllByRole('listitem')).toHaveLength(0)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('aPrintedIsbnShowsTheBookAndWaitsForTheReader', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ texts: ['ISBN 978-0-441-01359-3', 'ISBN 978-0-441-01359-3'] }))
    const row = (await screen.findByText('Dune')).closest('li') as HTMLElement
    expect(within(row).getByText('Not in your library')).toBeInTheDocument()
    expect(store.books()).toHaveLength(0)
    await user.click(within(row).getByRole('button', { name: 'To read' }))
    expect(await screen.findByText('Added to To read')).toBeInTheDocument()
  })

  const full: Found = {
    ...dune, publisher: 'Ace', year: 2005, pages: 592, edition: '2nd', translator: 'Ana Silva', description: 'A desert planet. <b>Spice</b>.',
  }
  const openDetails = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.click(await screen.findByRole('button', { name: /^Dune/ }))
    return screen.getByRole('dialog', { name: 'Dune' })
  }

  it('aFoundBookOpensItsDetailsAndIsAddedFromThem', async () => {
    const user = userEvent.setup()
    vi.spyOn(lookup, 'lookupIsbn').mockResolvedValueOnce(full)
    show(fakeDevices({ codes: [DUNE] }))
    const details = await openDetails(user)
    expect(within(details).getByText('Frank Herbert', { selector: '.release__text > span' })).toBeInTheDocument()
    const facts = [...details.querySelectorAll('dl > div')].map((d) => [...d.children].map((c) => c.textContent))
    expect(facts).toEqual([['Publisher', 'Ace'], ['Edition', '2nd'], ['Translated by', 'Ana Silva'], ['Published', '2005'], ['Pages', '592'], ['ISBN', DUNE]])
    // A source's text is shown as text.
    expect(within(details).getByText('A desert planet. <b>Spice</b>.')).toBeInTheDocument()
    expect(store.books()).toHaveLength(0)
    await user.click(within(details).getByRole('button', { name: 'To buy' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(await screen.findByText('Added to To buy')).toBeInTheDocument()
    expect(store.books()[0]).toMatchObject({ status: 'WISHLIST', publisher: 'Ace', pageCount: 592 })
  })

  it('closingTheDetailsDecidesNothing', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }))
    const details = await openDetails(user)
    // Only what is known is listed.
    expect([...details.querySelectorAll('dt')].map((d) => d.textContent)).toEqual(['ISBN'])
    await user.click(within(details).getByRole('button', { name: 'Close' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Not in your library')).toBeInTheDocument()
    expect(within(await openDetails(user)).getByRole('button', { name: 'Skip' })).toBeInTheDocument()
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Skip' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Not added')).toBeInTheDocument()
    expect(store.books()).toHaveLength(0)
  })

  it('nothingIsReadBehindTheDetails', async () => {
    const user = userEvent.setup()
    const codes: (string | null)[] = [DUNE]
    const devices = { ...fakeDevices(), barcode: async () => ({ read: () => codes.shift() ?? null }) }
    show(devices)
    const details = await openDetails(user)
    codes.push('9780141439587')
    await act(() => new Promise((r) => setTimeout(r, 500)))
    expect(screen.getAllByRole('listitem')).toHaveLength(1)
    await user.click(within(details).getByRole('button', { name: 'Close' }))
    await waitFor(() => expect(screen.getAllByRole('listitem')).toHaveLength(2))
  })

  it('onAShelfTheDetailsOfferToReadReadAndSkip', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }), { shelfId: 's1', title: 'Shelf A1' })
    const details = await openDetails(user)
    expect(within(details).getAllByRole('button').map((b) => b.textContent)).toEqual(['To read', 'Read', 'Skip', 'Close'])
    await user.click(within(details).getByRole('button', { name: 'Read' }))
    await waitFor(() => expect(store.books().find((b) => b.isbn === DUNE)).toMatchObject({ shelfId: 's1', status: 'READ', dateRead: null }))
  })

  it('aPrintedIsbnReadOnceIsNotListed', async () => {
    // One misread of the printed digits, then a different reading: neither is listed.
    show(fakeDevices({ texts: ['ISBN 978-0-441-01359-3', 'ISBN 978-0-14-143958-7'] }))
    await act(() => new Promise((r) => setTimeout(r, 600)))
    expect(screen.queryAllByRole('listitem')).toHaveLength(0)
  })

  it('theSameBookInViewIsListedOnce', async () => {
    show(fakeDevices({ codes: [DUNE, DUNE, DUNE, DUNE] }))
    await screen.findByText('Dune')
    await act(() => new Promise((r) => setTimeout(r, 700)))
    expect(screen.getAllByRole('listitem')).toHaveLength(1)
  })

  it('noCameraSaysSoAndEnterIsbnManuallyStillWorks', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ refuse: true }))
    expect(await screen.findByRole('alert')).toHaveTextContent("The camera isn't available")
    await user.click(screen.getByRole('button', { name: 'Enter manually' }))
    // Its own screen over the scan, as from the Add page: the book's details, ISBN and Look up.
    const screenOver = screen.getByRole('dialog', { name: 'Enter manually' })
    await user.click(within(screenOver).getByRole('button', { name: 'Enter ISBN with the keypad' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '0441013593') await user.click(within(pad).getByRole('button', { name: d }))
    await user.click(within(pad).getByRole('button', { name: 'Look up' }))
    expect(await within(screenOver).findByDisplayValue('Dune')).toBeInTheDocument()
    await user.click(within(within(screenOver).getByRole('group', { name: 'Add to' })).getByRole('button', { name: 'To read' }))
    // Back on the scan, the book is listed with the scanned ones.
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Enter manually' })).not.toBeInTheDocument())
    expect(screen.getByRole('list', { name: 'Scanned books' })).toHaveTextContent('Dune')
    expect(store.books().find((b) => b.isbn === DUNE)?.status).toBe('TO_READ')
  })

  it('backFromEnterIsbnManuallyKeepsTheScannedBooks', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }))
    expect(await screen.findByText('Dune')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Enter manually' }))
    await user.click(within(screen.getByRole('dialog', { name: 'Enter manually' })).getByRole('button', { name: '← Back' }))
    expect(screen.queryByRole('dialog', { name: 'Enter manually' })).not.toBeInTheDocument()
    expect(screen.getByText('Dune')).toBeInTheDocument()
  })

  it('onAShelfABookEnteredByHandGoesOnTheShelf', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ refuse: true }), { shelfId: 's1', title: 'Shelf A1' })
    await user.click(screen.getByRole('button', { name: 'Enter manually' }))
    const over = screen.getByRole('dialog', { name: 'Enter manually' })
    const addTo = within(over).getByRole('group', { name: 'Add to' })
    // In your hands on a shelf: no To buy, as the app's.
    expect(within(addTo).getAllByRole('button').map((b) => b.textContent)).toEqual(['To read', 'Read'])
    await user.type(within(over).getByLabelText('Title *'), 'Mine')
    await user.click(within(addTo).getByRole('button', { name: 'Read' }))
    await waitFor(() => expect(store.books().find((b) => b.title === 'Mine')).toMatchObject({ shelfId: 's1', status: 'READ', dateRead: null }))
  })

  it('aCameraThatWontPlayByItselfOffersAStartButton', async () => {
    // Safari can refuse to play the camera picture without a tap: the picture stays black until the reader taps.
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    const user = userEvent.setup()
    show(fakeDevices())
    await user.click(await screen.findByRole('button', { name: 'Start the camera' }))
    expect(play).toHaveBeenCalled()
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Start the camera' })).not.toBeInTheDocument())
    play.mockRestore()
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

  it('coverModeProposesTitleAndAuthorAndAdds', async () => {
    const user = userEvent.setup()
    show(fakeDevices())
    await addFromTheCover(user)
    const book = store.books().find((b) => b.title === 'O Primo Basílio')
    expect(book).toMatchObject({ authors: 'Eça de Queirós', isbn: null, coverUrl: 'photo' })
    expect(upload).toHaveBeenCalledWith(book?.id, expect.anything())
  })

  it('aCatalogueMatchOffersUseDetails', async () => {
    const user = userEvent.setup()
    catalogue.push(
      { ...dune, isbn: '9780141439587', title: 'O Primo Basílio', authors: ['Outra Pessoa'], publisher: 'Outra', year: 1990 },
      { ...dune, isbn: '9780141439587', title: 'O primo Basílio: episódio doméstico', authors: ['Eça de Queirós'], publisher: 'Livros do Brasil', year: 1878, coverUrl: 'https://c/x.jpg' },
    )
    show(fakeDevices())
    await addFromTheCover(user)
    expect(await screen.findByText('Found: Livros do Brasil, 1878')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Use details' }))
    const book = store.books().find((b) => b.title === 'O Primo Basílio')
    expect(book).toMatchObject({ publisher: 'Livros do Brasil', publishedYear: 1878, isbn: '9780141439587', coverUrl: 'photo' })
    expect(screen.queryByRole('button', { name: 'Use details' })).not.toBeInTheDocument()
  })

  it('aBookNoCatalogueKnowsIsAddedFromItsCover', async () => {
    const user = userEvent.setup()
    vi.spyOn(lookup, 'lookupIsbn').mockResolvedValueOnce(null)
    show(fakeDevices({ codes: [DUNE] }))
    await user.click(await screen.findByRole('button', { name: 'Scan its cover' }))
    expect(screen.getByRole('button', { name: 'Cover' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.queryByRole('button', { name: 'Add by hand' })).not.toBeInTheDocument()
  })

  it('onAShelfAnEbookSaysWhatToDo', async () => {
    const r = addBook(store, { isbn: DUNE, title: 'Dune', authors: ['Frank Herbert'], publisher: null, year: null, pages: null, coverUrl: null, description: null })
    store.edit('books', r.id, { medium: 'EBOOK' })
    show(fakeDevices({ codes: [DUNE] }), { shelfId: 's1', title: 'Shelf A1' })
    expect(await screen.findByText('This is an ebook. Change it to Paper on its page first.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Undo' })).not.toBeInTheDocument()
    expect(store.book(r.id)?.shelfId).toBeNull()
  })

  it('onAShelfTheTitleNamesTheShelfAndBooksGoOnIt', async () => {
    const user = userEvent.setup()
    show(fakeDevices({ codes: [DUNE] }), { shelfId: 's1', title: 'Shelf A1' })
    expect(screen.getByRole('heading', { name: 'Scan onto Shelf A1' })).toBeInTheDocument()
    const row = (await screen.findByText('Dune')).closest('li') as HTMLElement
    await user.click(within(row).getByRole('button', { name: 'To read' }))
    await waitFor(() => expect(store.books().find((b) => b.isbn === DUNE)?.shelfId).toBe('s1'))
  })
})
