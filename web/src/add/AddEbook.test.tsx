import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { openShelf, type EbookShelf } from '../ebooks/shelf'
import { testEpub } from '../ebooks/testZip'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { ToastContext } from '../ui/toastContext'
import { AddEbook } from './AddEbook'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

function book(over: Partial<Book> = {}): Book {
  return {
    id: 'b1', isbn: null, title: 'Os Maias', authors: 'Eça de Queirós', publisher: null, publishedYear: null, pageCount: null,
    coverUrl: null, description: null, status: 'TO_READ', rating: null, notes: '', dateAdded: 1, dateRead: null,
    dateStarted: null, currentPage: null, progressPercent: null, review: '', tags: [], series: null, seriesNumber: null,
    lentTo: null, lentOn: null, shelfId: null, shelfPosition: null, edition: null, translator: null, medium: null, deleted: false, ...over,
  }
}
const opf = (title: string, author = 'Eça de Queirós') =>
  `<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>${title}</dc:title><dc:creator>${author}</dc:creator></metadata></package>`
const epub = (title = 'Os Maias', extra: [string, string][] = []) => new File([testEpub(opf(title), extra)], 'file.epub', { type: 'application/epub+zip' })

const PAPER = 'This is a paper book. Adding the file makes it an ebook and takes it off its shelf.'
const REPLACE = 'This book already has an ebook file here. Replace it?'

let store: LibraryStore
let shelf: EbookShelf
let kept: Promise<EbookShelf | null>
const onOpen = vi.fn()
const onRead = vi.fn()
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
  await store.load()
  shelf = (await openShelf('u1'))!
  kept = Promise.resolve(shelf)
  onOpen.mockClear()
  onRead.mockClear()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

const show = (installed = true) => render(<AddEbook store={store} installed={installed} shelf={kept} onOpen={onOpen} onRead={onRead} />)
const pick = (file: File) => userEvent.upload(screen.getByLabelText('Ebook file'), file)
const button = (name: string) => screen.getByRole('button', { name })

describe('adding an ebook', () => {
  it('aNewBookIsShownThenKept', async () => {
    show()
    expect(button('Add an ebook')).toBeEnabled()
    await pick(epub())
    expect(await screen.findByText('Os Maias')).toBeInTheDocument()
    expect(screen.getByText('Eça de Queirós')).toBeInTheDocument()
    expect(screen.getByText('New book')).toBeInTheDocument()
    expect(store.books()).toEqual([])
    await userEvent.click(button('Add to To read'))
    expect(await screen.findByText(/Added Os Maias\./)).toBeInTheDocument()
    const [added] = store.books()
    expect(added).toMatchObject({ title: 'Os Maias', status: 'TO_READ', medium: 'EBOOK' })
    expect(await shelf.info(added.id)).not.toBeNull()
    expect(screen.queryByRole('button', { name: 'Read now' })).not.toBeInTheDocument()
    await userEvent.click(button('Open it'))
    expect(onOpen).toHaveBeenCalledWith(added.id)
    expect(onRead).not.toHaveBeenCalled()
  })

  it('readNowOpensTheReader', async () => {
    show()
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Read now' }))
    await waitFor(() => expect(onRead).toHaveBeenCalledWith(store.books()[0].id))
    expect(store.books()[0].status).toBe('READING')
  })

  it('aBookThereGetsTheFile', async () => {
    store.create(book({ status: 'READ', medium: 'EBOOK' }))
    show()
    await pick(epub())
    expect(await screen.findByText('Already in Read')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Add to To read' })).not.toBeInTheDocument()
    await userEvent.click(button('Add the file to this book'))
    await waitFor(async () => expect(await shelf.info('b1')).not.toBeNull())
    expect(store.books()).toHaveLength(1)
    expect(store.book('b1')?.status).toBe('READ')
  })

  it('aPaperBookAsksFirst', async () => {
    store.create(book({ shelfId: 's1', shelfPosition: 1 }))
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    show()
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Read now' }))
    expect(confirm).toHaveBeenCalledWith(PAPER)
    expect(store.book('b1')).toMatchObject({ medium: null, shelfId: 's1' })
    expect(await shelf.ids()).toEqual([])
    expect(button('Read now')).toBeEnabled()
    confirm.mockReturnValue(true)
    await userEvent.click(button('Read now'))
    await waitFor(() => expect(onRead).toHaveBeenCalledWith('b1'))
    expect(store.book('b1')).toMatchObject({ medium: 'EBOOK', shelfId: null })
  })

  it('aFileAlreadyHereAsksFirst', async () => {
    store.create(book({ medium: 'EBOOK' }))
    await shelf.put('b1', new File(['old'], 'old.epub'))
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    show()
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Add the file to this book' }))
    await waitFor(() => expect(confirm).toHaveBeenCalledWith(REPLACE))
    expect((await shelf.info('b1'))?.name).toBe('old.epub')
    confirm.mockReturnValue(true)
    await userEvent.click(button('Add the file to this book'))
    await waitFor(async () => expect((await shelf.info('b1'))?.name).toBe('file.epub'))
    expect(confirm).toHaveBeenCalledTimes(2)
  })

  it('aFileThatCantBeReadSaysWhyAndOffersNothing', async () => {
    show()
    await pick(epub('X', [['META-INF/rights.xml', '<r/>']]))
    expect(await screen.findByRole('alert')).toHaveTextContent('This book is protected with Adobe DRM. Read it in Adobe Digital Editions.')
    expect(screen.queryByRole('button', { name: 'Read now' })).not.toBeInTheDocument()
    await pick(new File(['%PDF'], 'a.epub'))
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent("That file isn't an EPUB."))
    await pick(epub())
    expect(await screen.findByText('New book')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('whatGoesWrongIsSaidAndCanBeTriedAgain', async () => {
    vi.spyOn(shelf, 'keep').mockRejectedValueOnce(new Error('no room'))
    show()
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Add to To read' }))
    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't keep the ebook. Free some space on this device, then try again.")
    expect(store.books()).toEqual([])
    await userEvent.click(button('Add to To read'))
    expect(await screen.findByText(/Added Os Maias\./)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('aDeviceThatCantKeepEbooksSaysSo', async () => {
    kept = Promise.resolve(null)
    show()
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Add to To read' }))
    expect(await screen.findByRole('alert')).toHaveTextContent("This device can’t keep ebooks.")
    expect(store.books()).toEqual([])
  })

  it('theLastFilePickedIsTheOneShown', async () => {
    show()
    await pick(epub('Primeiro'))
    expect(await screen.findByText('Primeiro')).toBeInTheDocument()
    await pick(epub('Segundo'))
    expect(await screen.findByText('Segundo')).toBeInTheDocument()
    expect(screen.queryByText('Primeiro')).not.toBeInTheDocument()
  })

  it('aDoublePressKeepsItOnce', async () => {
    let finish = () => {}
    const real = shelf.keep.bind(shelf)
    vi.spyOn(shelf, 'keep').mockImplementation(async (...args) => {
      await new Promise<void>((r) => (finish = r))
      await real(...args)
    })
    show()
    await pick(epub())
    const add = await screen.findByRole('button', { name: 'Add to To read' })
    act(() => {
      add.click()
      add.click()
    })
    await waitFor(() => expect(shelf.keep).toHaveBeenCalled())
    expect(button('Read now')).toBeDisabled()
    expect(button('Add an ebook')).toBeDisabled()
    // Still what it was when pressed.
    expect(screen.getByText('New book')).toBeInTheDocument()
    expect(screen.getByText('Adding the book…')).toBeInTheDocument()
    act(() => finish())
    expect(await screen.findByText(/Added Os Maias\./)).toBeInTheDocument()
    expect(store.books()).toHaveLength(1)
    expect(button('Add an ebook')).toBeEnabled()
  })

  it('leavingThePageMeanwhileDoesNotOpenTheReader', async () => {
    const toast = { show: vi.fn() }
    let finish = () => {}
    const real = shelf.keep.bind(shelf)
    vi.spyOn(shelf, 'keep').mockImplementation(async (...args) => {
      await new Promise<void>((r) => (finish = r))
      await real(...args)
    })
    const page = (
      <ToastContext.Provider value={toast}>
        <AddEbook store={store} installed shelf={kept} onOpen={onOpen} onRead={onRead} />
      </ToastContext.Provider>
    )
    const first = render(page)
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Read now' }))
    await waitFor(() => expect(shelf.keep).toHaveBeenCalled())
    first.unmount()
    finish()
    await waitFor(() => expect(toast.show).toHaveBeenCalledWith('Added Os Maias.', expect.objectContaining({ label: 'Open it' })))
    expect(onRead).not.toHaveBeenCalled()
    ;(toast.show.mock.calls[0][1] as { run: () => void }).run()
    expect(onOpen).toHaveBeenCalledWith(store.books()[0].id)

    vi.mocked(shelf.keep).mockImplementation(async () => {
      await new Promise<void>((r) => (finish = r))
      throw new Error('no room')
    })
    const second = render(page)
    await pick(epub('Outro'))
    await userEvent.click(await screen.findByRole('button', { name: 'Add to To read' }))
    await waitFor(() => expect(shelf.keep).toHaveBeenCalledTimes(2))
    second.unmount()
    finish()
    await waitFor(() => expect(toast.show).toHaveBeenLastCalledWith("Couldn't keep the ebook. Free some space on this device, then try again."))
  })

  it('whatHappensIsAnnouncedAndFocusGoesOn', async () => {
    show()
    const status = screen.getByRole('status')
    await pick(epub())
    await waitFor(() => expect(status).toHaveTextContent('Os Maias'))
    expect(status).toHaveTextContent('New book')
    await userEvent.click(button('Add to To read'))
    await waitFor(() => expect(status).toHaveTextContent('Added Os Maias.'))
    expect(button('Open it')).toHaveFocus()
  })

  it('aFileThatCantBeReadSaysSo', async () => {
    vi.spyOn(FileReader.prototype, 'readAsArrayBuffer').mockImplementation(function (this: FileReader) {
      setTimeout(() => this.onerror?.(new ProgressEvent('error') as ProgressEvent<FileReader>))
    })
    show()
    await pick(epub())
    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't read that file. Choose it again.")
  })

  it('theFileHereIsNotReadToAskAboutIt', async () => {
    store.create(book({ medium: 'EBOOK' }))
    await shelf.put('b1', new File(['old'], 'old.epub'))
    const info = vi.spyOn(shelf, 'info')
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    show()
    await pick(epub())
    await userEvent.click(await screen.findByRole('button', { name: 'Read now' }))
    await waitFor(() => expect(window.confirm).toHaveBeenCalledWith(REPLACE))
    expect(info).not.toHaveBeenCalled()
  })

  it('inABrowserTabItIsForThePhone', () => {
    show(false)
    expect(button('Add an ebook')).toBeDisabled()
    expect(screen.getByText('Add ebooks in the Libravio app on your phone')).toBeInTheDocument()
    expect(screen.queryByLabelText('Ebook file')).not.toBeInTheDocument()
  })
})
