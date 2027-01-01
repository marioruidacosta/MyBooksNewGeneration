import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Found, Lookup } from '../add/lookup'
import type { CoverStorage } from '../covers/storage'
import { rowKey, type SyncApi } from '../sync/api'
import type { Book } from '../sync/model'
import { LibraryStore } from '../sync/store'
import { bookOf } from '../test-books'
import { EditBookPage } from './EditBookPage'

const T = 15_000
const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}
const found: Found = {
  isbn: '9789720047144', title: 'Another title', authors: ['Someone else'], publisher: 'Caminho', year: 1995, pages: 300, coverUrl: null, description: null,
}
const png = () => new File(['png'], 'cover.png', { type: 'image/png' })

let store: LibraryStore
beforeEach(async () => {
  globalThis.indexedDB = new IDBFactory()
  URL.createObjectURL = vi.fn(() => 'blob:photo')
  URL.revokeObjectURL = vi.fn()
  store = new LibraryStore({ api, owner: 'u1', pollMs: 0, retryDelays: [60_000] })
  await store.load()
})
afterEach(async () => {
  vi.restoreAllMocks()
  await store.close()
})

function show(over: Partial<Book> = {}, lookup?: Partial<Lookup>) {
  store.create(bookOf({ id: '1', title: 'Blindness', authors: 'José Saramago', ...over }))
  const edit = vi.spyOn(store, 'edit')
  const upload = vi.fn(async () => ({ error: null as { message: string } | null }))
  const storage: CoverStorage = { from: () => ({ upload, createSignedUrls: async () => ({ data: [], error: null }) }) }
  const shrink = vi.fn(async () => new Blob(['jpeg'], { type: 'image/jpeg' }))
  const onClose = vi.fn()
  render(
    <EditBookPage
      store={store} owner="u1" id="1" storage={storage} shrink={shrink} onClose={onClose}
      lookup={{ lookupIsbn: async () => null, searchTitle: async () => [], ...lookup }}
    />,
  )
  return { edit, upload, shrink, onClose, user: userEvent.setup({ delay: null }) }
}
const save = () => screen.getByRole('button', { name: 'Save' })

describe('the Edit book page', () => {
  it('nothingIsSavedUntilSave', async () => {
    const { edit, onClose, user } = show()
    const typed: [string, string][] = [
      ['Title', ' Ensaio '], ['Authors', ' & Co'], ['Publisher', ' Caminho'], ['Edition', '2ª ed'], ['Translator', 'Ana Lopes'],
      ['Year', '1995'], ['Pages', '310'], ['Series', 'Saga'], ['Series number', '2'], ['Description', 'A plague of white'],
    ]
    for (const [label, text] of typed) await user.type(screen.getByLabelText(label), text)
    await user.tab()
    expect(edit).not.toHaveBeenCalled()

    await user.click(save())
    expect(edit.mock.calls).toEqual([['books', '1', {
      title: 'Blindness Ensaio', authors: 'José Saramago & Co', publisher: 'Caminho', edition: '2ª ed', translator: 'Ana Lopes',
      published_year: 1995, page_count: 310, series: 'Saga', series_number: '2', description: 'A plague of white',
    }]])
    expect(onClose).toHaveBeenCalledTimes(1)
  }, T)

  it('savingWhatIsUnchangedWritesNothing', async () => {
    const { edit, onClose, user } = show({ pageCount: 310, publishedYear: 1995, publisher: 'Caminho', isbn: 'an odd one' })
    await user.clear(screen.getByLabelText('Pages'))
    await user.type(screen.getByLabelText('Pages'), '310')
    await user.click(save())
    expect(edit).not.toHaveBeenCalled()
    expect(onClose).toHaveBeenCalledTimes(1)
  }, T)

  /** Only what this page changed: what another device changed meanwhile stays. */
  it('aChangeFromAnotherDeviceStays', async () => {
    const { user } = show({ publisher: 'Caminho' })
    act(() => store.edit('books', '1', { publisher: 'Porto Editora' }))
    await user.type(screen.getByLabelText('Year'), '1995')
    await user.click(save())
    expect(store.book('1')).toMatchObject({ publisher: 'Porto Editora', publishedYear: 1995 })
  }, T)

  it('anEmptiedFieldIsNone', async () => {
    const { edit, user } = show({ publisher: 'Caminho', pageCount: 310, description: 'x' })
    for (const label of ['Authors', 'Publisher', 'Pages', 'Description']) await user.clear(screen.getByLabelText(label))
    await user.click(save())
    expect(edit.mock.calls.map((c) => c[2])).toEqual([{ authors: '', publisher: null, page_count: null, description: null }])
  }, T)

  it.each([
    ['Title', '  ', 'Title is required'],
    ['Year', '19x5', 'The year must be a whole number.'],
    ['Pages', '-3', 'The number of pages must be a whole number.'],
    ['ISBN', '978123', 'Invalid ISBN. Check the digits, or leave it empty.'],
    ['ISBN', '9781590171998', 'This ISBN is already in your library'],
    ['Series', 'x'.repeat(101), 'Series is too long'],
  ])('aProblemWith%sIsSaidAndNothingIsSaved: %s', async (label, value, message) => {
    store.create(bookOf({ id: '2', title: 'Stoner', isbn: '9781590171998' }))
    const { edit, onClose, user } = show()
    fireEvent.change(screen.getByLabelText(label), { target: { value } })
    await user.click(save())
    expect(screen.getByRole('alert')).toHaveTextContent(message)
    // The box it is about gets the focus: on a phone it may be off the screen.
    expect(screen.getByLabelText(label)).toHaveFocus()
    expect(screen.getByLabelText(label)).toHaveAccessibleDescription(expect.stringContaining(message))
    expect(edit).not.toHaveBeenCalled()
    expect(onClose).not.toHaveBeenCalled()
    await user.type(screen.getByLabelText(label), '{Backspace}')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  }, T)

  it('cancelLeavesAtOnceWithNothingChanged', async () => {
    const { edit, onClose, user } = show()
    await user.type(screen.getByLabelText('Year'), '1')
    await user.clear(screen.getByLabelText('Year'))
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(onClose).toHaveBeenCalledTimes(1)
    expect(edit).not.toHaveBeenCalled()
  }, T)

  it('cancelAsksFirstWithSomethingChanged', async () => {
    const { edit, onClose, user } = show()
    await user.type(screen.getByLabelText('Year'), '1995')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(within(screen.getByRole('dialog', { name: 'Leave without saving?' })).getByRole('button', { name: 'Keep editing' }))
    expect(onClose).not.toHaveBeenCalled()
    expect(screen.getByLabelText('Year')).toHaveValue('1995')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(screen.getByRole('button', { name: 'Leave' }))
    expect(onClose).toHaveBeenCalledTimes(1)
    expect(edit).not.toHaveBeenCalled()
  }, T)

  it('typingACompleteIsbnFillsOnlyTheEmptyFields', async () => {
    const lookupIsbn = vi.fn(async () => found)
    const { edit, user } = show({}, { lookupIsbn })
    await user.type(screen.getByLabelText('ISBN'), '978-972-0-04714-4')
    await waitFor(() => expect(screen.getByLabelText('Publisher')).toHaveValue('Caminho'))
    expect(lookupIsbn).toHaveBeenCalledWith('9789720047144')
    expect(screen.getByLabelText('Title')).toHaveValue('Blindness')
    expect(screen.getByLabelText('Authors')).toHaveValue('José Saramago')
    expect(edit).not.toHaveBeenCalled()
    await user.click(save())
    expect(store.book('1')).toMatchObject({ isbn: '9789720047144', title: 'Blindness', publisher: 'Caminho', publishedYear: 1995, pageCount: 300 })
  }, T)

  it('theKeypadSetsTheIsbn', async () => {
    const { user } = show({}, { lookupIsbn: async () => found })
    await user.click(screen.getByRole('button', { name: 'Enter ISBN with the keypad' }))
    const pad = screen.getByRole('dialog', { name: 'Enter ISBN' })
    await user.click(within(pad).getByRole('button', { name: '978-' }))
    for (const d of '9720047144') await user.click(within(pad).getByRole('button', { name: d }))
    await user.click(within(pad).getByRole('button', { name: 'Look up' }))
    await waitFor(() => expect(screen.getByLabelText('Publisher')).toHaveValue('Caminho'))
  }, T)

  it('aChosenPictureIsUploadedOnSave', async () => {
    const { edit, upload, shrink, onClose, user } = show({ coverUrl: 'photo' })
    const file = png()
    await user.upload(screen.getByLabelText('Choose a picture', { selector: 'input' }), file)
    expect(shrink).toHaveBeenCalledWith(file)
    expect(await screen.findByRole('img', { name: 'Cover of Blindness' })).toHaveAttribute('src', 'blob:photo')
    expect(upload).not.toHaveBeenCalled()
    await user.click(save())
    await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1))
    expect(upload.mock.calls[0]).toEqual(['u1/1.jpg', expect.any(Blob), { upsert: true, contentType: 'image/jpeg' }])
    // Stamped anew, so that phones fetch the new picture.
    expect(edit).toHaveBeenCalledWith('books', '1', { cover_url: 'photo' }, { restamp: ['cover_url'] })
  }, T)

  it('aPictureThatCannotBeUploadedStaysAndTheRestIsSaved', async () => {
    const { upload, onClose, user } = show()
    upload.mockResolvedValueOnce({ error: { message: 'bucket says no' } })
    await user.type(screen.getByLabelText('Year'), '1995')
    await user.upload(screen.getByLabelText('Choose a picture', { selector: 'input' }), png())
    await screen.findByRole('img', { name: 'Cover of Blindness' })
    await user.click(save())
    expect(await screen.findByRole('alert')).toHaveTextContent("The cover couldn't be saved. Check your connection and try again.")
    expect(store.book('1')).toMatchObject({ publishedYear: 1995, coverUrl: null })
    expect(onClose).not.toHaveBeenCalled()
    await user.click(save())
    await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1))
    expect(store.book('1')?.coverUrl).toBe('photo')
  }, T)

  it('aLinkOrNoCoverIsSavedOnSave', async () => {
    const { edit, user } = show({ coverUrl: 'https://example.com/old.jpg' })
    await user.click(screen.getByRole('button', { name: 'Use a link' }))
    const link = screen.getByLabelText('Cover link')
    expect(link).toHaveFocus()
    await user.type(link, 'cover.jpg')
    await user.click(screen.getByRole('button', { name: 'Use link' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Paste a web link that starts with http:// or https://.')
    await user.clear(link)
    await user.type(link, 'https://example.com/c.jpg{Enter}')
    expect(screen.queryByLabelText('Cover link')).not.toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Cover of Blindness' })).toHaveAttribute('src', 'https://example.com/c.jpg')
    expect(edit).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Remove cover' }))
    expect(screen.getByRole('button', { name: 'Remove cover' })).toBeDisabled()
    await user.click(save())
    expect(edit.mock.calls.map((c) => c[2])).toEqual([{ cover_url: null }])
  }, T)

  it('aPictureCanBeDroppedOrPasted', async () => {
    const { shrink } = show()
    // In a text box a paste is the text's.
    fireEvent.paste(screen.getByLabelText('Description'), { clipboardData: { files: [png()], types: ['Files'] } })
    expect(shrink).not.toHaveBeenCalled()
    fireEvent.paste(document.body, { clipboardData: { files: [png()], types: ['Files'] } })
    await waitFor(() => expect(shrink).toHaveBeenCalledTimes(1))
    fireEvent.drop(screen.getByRole('main'), { dataTransfer: { files: [png()], types: ['Files'] } })
    await waitFor(() => expect(shrink).toHaveBeenCalledTimes(2))
    fireEvent.drop(screen.getByRole('main'), { dataTransfer: { files: [new File(['x'], 'a.txt', { type: 'text/plain' })], types: ['Files'] } })
    expect(await screen.findByRole('alert')).toHaveTextContent('That file is not a picture.')
  }, T)

  it('aMissingBookSaysSo', () => {
    render(<EditBookPage store={store} owner="u1" id="nope" onClose={() => {}} />)
    expect(screen.getByText(/isn.t in your library/)).toBeInTheDocument()
  })
})
