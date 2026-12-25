import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useSyncExternalStore } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { openShelf, type EbookShelf } from '../ebooks/shelf'
import { minimalEpub } from '../ebooks/testZip'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book, SyncRow } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ToastContext } from '../ui/toastContext'
import { BOOKCASE_PREFIX, toStored, type Bookcase } from './model'
import { WhereItIs } from './WhereItIs'

const windowCase: Bookcase = { id: 'w', name: 'By the window', room: 'Living room', columns: [{ id: 'c1', shelves: ['s1', 's2'] }], readOnly: false }
const A1 = 'Living room › By the window › Shelf A1'
const ASK = 'Change to Paper? Any ebook file of this book is removed from all your devices, with your place and bookmarks. Quotes stay.'

function book(over: Partial<Book> = {}): Book {
  return {
    id: 'b1', isbn: null, title: 'Emma', authors: 'Jane Austen', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const phoneEbook: SyncRow = {
  table: 'ebooks', id: 'b1', seq: 1, times: { format: 5 },
  fields: { format: 'EPUB', file_name: 'blindness.epub', size: 1234, deleted: false },
}
const epub = (name = 'Ensaio.epub') => new File([minimalEpub()], name, { type: 'application/epub+zip' })

const toast = { show: vi.fn() }
let store: LibraryStore
let shelf: EbookShelf
let clock = 1000

async function open(over: Partial<Book> = {}, rows: SyncRow[] = [], offline = false) {
  const api: SyncApi = {
    pull: async (after) => {
      if (offline) throw new Error('offline')
      return after === 0 ? { rows, last: rows.length } : { rows: [], last: after }
    },
    push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
    onPing: () => () => {},
  }
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000], now: () => clock++ })
  await store.load()
  store.setPref(BOOKCASE_PREFIX + 'w', toStored(windowCase))
  store.create(book(over))
}

function Live({ installed }: { installed: boolean }) {
  const b = useSyncExternalStore(store.subscribe, () => store.book('b1'))
  return b ? <WhereItIs store={store} book={b} installed={installed} shelf={installed ? shelfPromise : NONE} onRead={onRead} /> : null
}
const NONE = Promise.resolve(null)
let shelfPromise: Promise<EbookShelf | null>
const onRead = vi.fn()
const show = (installed = true) =>
  render(
    <ToastContext.Provider value={toast}>
      <Live installed={installed} />
    </ToastContext.Provider>,
  )
const choice = () => screen.getByRole('radiogroup', { name: 'Paper or ebook' })
const radio = (name: string) => within(choice()).getByRole('radio', { name })
const noEbookOptions = () => {
  for (const name of ['Add ebook', 'Read', 'Replace', 'Remove']) expect(screen.queryByRole('button', { name })).not.toBeInTheDocument()
}

beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  clock = 1000
  toast.show.mockClear()
  onRead.mockClear()
  shelf = (await openShelf('u1'))!
  shelfPromise = Promise.resolve(shelf)
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

describe('where it is: paper or ebook', () => {
  it('theRightSideIsChosen', async () => {
    await open({ medium: 'EBOOK' })
    show()
    expect(radio('Ebook')).toBeChecked()
    act(() => store.edit('books', 'b1', { medium: 'PAPER' }))
    expect(radio('Paper')).toBeChecked()
  })

  it('neverChosenAnEbookRecordMakesItAnEbook', async () => {
    await open({}, [phoneEbook])
    show()
    expect(radio('Ebook')).toBeChecked()
  })

  it('aBookNeverChosenWithNoEbookIsPaper', async () => {
    await open()
    show()
    expect(radio('Paper')).toBeChecked()
    expect(screen.getByRole('button', { name: 'Put on a shelf' })).toBeInTheDocument()
    noEbookOptions()
  })

  it('aNeverChosenBookWhoseFileIsHereIsAnEbookEvenOffline', async () => {
    await open({ shelfId: 's1', shelfPosition: 1 }, [], true)
    await shelf.put('b1', epub())
    show()
    expect(await screen.findByRole('button', { name: 'Read now' })).toBeInTheDocument()
    expect(radio('Ebook')).toBeChecked()
    expect(screen.queryByRole('button', { name: A1 })).not.toBeInTheDocument()
    // Chosen Paper, the file here has no say.
    act(() => store.edit('books', 'b1', { medium: 'PAPER' }))
    expect(radio('Paper')).toBeChecked()
  })

  it('anEbookOffersItsFileAndNoShelf', async () => {
    await open({ medium: 'EBOOK' })
    show()
    expect(await screen.findByRole('button', { name: 'Add ebook' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Put on a shelf' })).not.toBeInTheDocument()
    await userEvent.upload(screen.getByLabelText('Add ebook'), epub())
    expect(await screen.findByText('Ensaio.epub · 1 KB')).toBeInTheDocument()
    for (const name of ['Read now', 'Replace', 'Remove']) expect(screen.getByRole('button', { name })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Read now' }))
    expect(onRead).toHaveBeenCalledTimes(1)
  })

  it('addingAFileMakesItAnEbookAndKeepsItsFormerShelf', async () => {
    await open({ shelfId: 's1', shelfPosition: 1 }, [phoneEbook])
    show()
    expect(store.book('b1')?.medium).toBeNull()
    const put = vi.spyOn(shelf, 'put')
    await userEvent.upload(await screen.findByLabelText('Add ebook'), epub())
    await screen.findByText('Ensaio.epub · 1 KB')
    expect(store.book('b1')).toMatchObject({ medium: 'EBOOK', shelfId: 's1' })
    expect(put).toHaveBeenCalledTimes(1)
  })

  it('addingAFileIsANewerChoice', async () => {
    await open({ medium: 'EBOOK' })
    const before = store.bookTimes('b1').medium
    show()
    await userEvent.upload(await screen.findByLabelText('Add ebook'), epub())
    await screen.findByText('Ensaio.epub · 1 KB')
    expect(store.bookTimes('b1').medium).toBeGreaterThan(before)
  })

  it('choosingEbookTakesItOffTheShelfWithUndo', async () => {
    await open({ shelfId: 's1', shelfPosition: 3, medium: 'PAPER' })
    show()
    expect(screen.getByRole('button', { name: A1 })).toBeInTheDocument()
    await userEvent.click(radio('Ebook'))
    expect(store.book('b1')).toMatchObject({ medium: 'EBOOK', shelfId: null })
    expect(toast.show).toHaveBeenCalledWith('Taken off the shelf', expect.objectContaining({ label: 'Undo' }))
    act(() => (toast.show.mock.calls[0][1] as { run: () => void }).run())
    expect(store.book('b1')).toMatchObject({ medium: 'PAPER', shelfId: 's1', shelfPosition: 3 })
    expect(radio('Paper')).toBeChecked()
  })

  it('choosingEbookForABookOnNoShelfSaysNothing', async () => {
    await open()
    show()
    await userEvent.click(radio('Ebook'))
    expect(store.book('b1')?.medium).toBe('EBOOK')
    expect(toast.show).not.toHaveBeenCalled()
  })

  it('choosingPaperAlwaysAsks', async () => {
    await open({ medium: 'EBOOK' })
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    // A browser tab, with no file and no record: a file on the iPhone isn't known here.
    show(false)
    await userEvent.click(radio('Paper'))
    expect(confirm).toHaveBeenCalledWith(ASK)
    expect(store.book('b1')?.medium).toBe('EBOOK')
    expect(radio('Ebook')).toBeChecked()
    confirm.mockReturnValue(true)
    await userEvent.click(radio('Paper'))
    await waitFor(() => expect(store.book('b1')?.medium).toBe('PAPER'))
    expect(screen.getByRole('button', { name: 'Put on a shelf' })).toBeInTheDocument()
  })

  it('choosingPaperRemovesTheFileHere', async () => {
    await open({ medium: 'EBOOK' }, [phoneEbook])
    await shelf.put('b1', epub())
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    show()
    await screen.findByRole('button', { name: 'Read now' })
    await userEvent.click(radio('Paper'))
    await waitFor(() => expect(store.book('b1')?.medium).toBe('PAPER'))
    expect(await shelf.info('b1')).toBeNull()
    expect(store.ebook('b1')).toBeUndefined()
    noEbookOptions()
    // Back to Ebook: no file any more.
    await userEvent.click(radio('Ebook'))
    expect(await screen.findByRole('button', { name: 'Add ebook' })).toBeInTheDocument()
  })

  it('aFileLetGoMeanwhileIsNotOffered', async () => {
    await open({ medium: 'EBOOK' })
    await shelf.put('b1', epub())
    show()
    await screen.findByRole('button', { name: 'Read now' })
    // Paper chosen on another device, and its file let go of here by the pruning.
    act(() => store.edit('books', 'b1', { medium: 'PAPER' }))
    await shelf.remove('b1')
    await userEvent.click(radio('Ebook'))
    expect(await screen.findByRole('button', { name: 'Add ebook' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Read now' })).not.toBeInTheDocument()
  })

  it('aFileThatCantBeRemovedKeepsItAnEbook', async () => {
    await open({ medium: 'EBOOK' })
    await shelf.put('b1', epub())
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    vi.spyOn(shelf, 'remove').mockRejectedValue(new Error('no room'))
    show()
    await screen.findByRole('button', { name: 'Read now' })
    await userEvent.click(radio('Paper'))
    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't remove the ebook. Try again.")
    expect(store.book('b1')?.medium).toBe('EBOOK')
    expect(radio('Ebook')).toBeChecked()
  })

  it('aFormerShelfShowsAgainAsPaper', async () => {
    // Never chosen, on a shelf and with an ebook record: an ebook until chosen, and nothing is lost.
    await open({ shelfId: 's1', shelfPosition: 1 }, [phoneEbook])
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    show(false)
    expect(radio('Ebook')).toBeChecked()
    expect(screen.queryByRole('button', { name: A1 })).not.toBeInTheDocument()
    await userEvent.click(radio('Paper'))
    expect(await screen.findByRole('button', { name: A1 })).toBeInTheDocument()
    expect(screen.getByText('1st from the left')).toBeInTheDocument()
  })

  it('inABrowserTabAnEbookIsReadOnThePhone', async () => {
    await open({ medium: 'EBOOK' }, [phoneEbook])
    show(false)
    expect(screen.getByRole('button', { name: 'Read now' })).toBeDisabled()
    expect(screen.getByText(/On a phone: blindness\.epub/)).toBeInTheDocument()
    expect(screen.getByText('Read it in the Libravio app on your phone')).toBeInTheDocument()
    for (const name of ['Add ebook', 'Replace', 'Remove']) expect(screen.queryByRole('button', { name })).not.toBeInTheDocument()
  })

  it('inABrowserTabAnEbookNoPhoneToldOfHasNoPhoneLine', async () => {
    await open({ medium: 'EBOOK' })
    show(false)
    expect(screen.getByRole('button', { name: 'Read now' })).toBeDisabled()
    expect(screen.queryByText(/On a phone/)).not.toBeInTheDocument()
  })

  it('aToBuyBookShowsNothingUnlessItsFileIsHere', async () => {
    await open({ status: 'WISHLIST', medium: 'EBOOK' })
    const { unmount } = show()
    await act(async () => new Promise((r) => setTimeout(r, 30)))
    expect(screen.queryByText('Where it is')).not.toBeInTheDocument()
    unmount()
    await shelf.put('b1', epub())
    show()
    expect(await screen.findByRole('button', { name: 'Read now' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Where it is' })).toBeInTheDocument()
    expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument()
  })
})
