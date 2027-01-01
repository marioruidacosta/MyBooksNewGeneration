import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { rowKey, type SyncApi } from '../sync/api'
import { LibraryStore } from '../sync/store'
import { ToastProvider } from '../ui/Toast'
import { FakeRecognition, fakeSpeech } from '../voice/fakeSpeech'
import { Field } from './Field'
import { QuoteList } from './QuoteList'

beforeEach(() => {
  localStorage.clear()
  fakeSpeech()
})
afterEach(() => void vi.unstubAllGlobals())

describe('speaking into a book', () => {
  it('savesTheNotesOnceWhenTheSpeakingStops', async () => {
    const save = vi.fn<(text: string) => boolean>(() => true)
    const user = userEvent.setup({ delay: null })
    render(<Field label="Notes" kind="area" speak="Speak your notes" shown="Slow start." limit={500} onCommit={save} />)
    await user.click(screen.getByRole('button', { name: 'Speak your notes' }))
    FakeRecognition.last.say('the end is wonderful')
    expect(screen.getByLabelText('Notes')).toHaveValue('Slow start. The end is wonderful')
    expect(save).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Stop' }))
    expect(save.mock.calls).toEqual([['Slow start. The end is wonderful']])
  })
  it('keepsWhatWasSaidWhenThePageIsLeftBeforeStop', async () => {
    const save = vi.fn<(text: string) => boolean>(() => true)
    const user = userEvent.setup({ delay: null })
    const page = render(<Field label="Notes" kind="area" speak="Speak your notes" shown="" limit={500} onCommit={save} />)
    await user.click(screen.getByRole('button', { name: 'Speak your notes' }))
    FakeRecognition.last.partly('the end')
    page.unmount()
    expect(save.mock.calls).toEqual([['The end']])
  })
  it('aFieldThatIsntSpokenHasNoMicrophone', () => {
    render(<Field label="Notes" kind="area" shown="" onCommit={() => true} />)
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
  it('aQuoteIsSpokenAndThenSaved', async () => {
    globalThis.indexedDB = new IDBFactory()
    const api: SyncApi = {
      pull: async () => ({ rows: [], last: 0 }),
      push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
      onPing: () => () => {},
    }
    const store = new LibraryStore({ api, owner: 'u1', retryDelays: [60_000], pollMs: 0 })
    await store.load()
    const user = userEvent.setup({ delay: null })
    render(<ToastProvider><QuoteList store={store} bookId="1" /></ToastProvider>)
    await user.click(screen.getByRole('button', { name: /add.*quote/i }))
    await user.click(screen.getByRole('button', { name: 'Speak the quote' }))
    FakeRecognition.last.say('it was the best of times')
    await user.click(screen.getByRole('button', { name: 'Stop' }))
    await user.click(screen.getByRole('button', { name: /^(save|add)/i }))
    expect(store.quotes('1').map((q) => q.text)).toEqual(['It was the best of times'])
    await act(() => store.close())
  })
})
