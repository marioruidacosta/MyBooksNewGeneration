import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const h = vi.hoisted(() => ({ signOut: vi.fn(() => Promise.resolve({ error: null })) }))

vi.mock('./supabase', () => ({
  supabase: {
    auth: {
      getSession: () => Promise.resolve({ data: { session: { user: { id: 'u1', email: 'ana@example.com' } } }, error: null }),
      onAuthStateChange: () => ({ data: { subscription: { unsubscribe: () => {} } } }),
      signOut: h.signOut,
    },
    storage: {},
  },
}))

import { App } from './App'
import { rowKey, type SyncApi } from './sync/api'
import { clearMedia, setPhone } from './test-media'
import { pageTitle } from './shell/pageTitle'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
  window.localStorage.clear()
  window.history.pushState({}, '', '/MyBooksNewGeneration/app/')
})
afterEach(() => clearMedia())


const at = (path: string) => window.history.pushState({}, '', `/MyBooksNewGeneration/app/${path}`)

describe('leaving a book half typed', () => {
  it('aLinkInTheTopBarAsksFirstAndLeaveFollowsIt', async () => {
    setPhone(false)
    const user = userEvent.setup({ delay: null })
    at('add/manual')
    render(<App createApi={() => api} />)
    await user.type(await screen.findByLabelText('Title *'), 'Mine')
    await user.click(screen.getByRole('link', { name: 'Library' }))
    await user.click(await screen.findByRole('button', { name: 'Keep editing' }))
    expect(screen.getByLabelText('Title *')).toHaveValue('Mine')
    await user.click(screen.getByRole('link', { name: 'Library' }))
    await user.click(await screen.findByRole('button', { name: 'Leave' }))
    expect(await screen.findByRole('searchbox', { name: 'Search' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  }, 15_000)

  it('thePagesOwnBackAsksOnlyOnce', async () => {
    setPhone(false)
    const user = userEvent.setup({ delay: null })
    at('add/manual')
    render(<App createApi={() => api} />)
    await user.type(await screen.findByLabelText('Title *'), 'Mine')
    await user.click(screen.getByRole('button', { name: '← Back' }))
    await user.click(await screen.findByRole('button', { name: 'Leave' }))
    expect(await screen.findByRole('heading', { name: 'Add a book' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  }, 15_000)

  it('addingTheBookAsksNothing', async () => {
    setPhone(false)
    const user = userEvent.setup({ delay: null })
    at('add/manual')
    render(<App createApi={() => api} />)
    await user.type(await screen.findByLabelText('Title *'), 'Mine')
    await user.click(screen.getByRole('button', { name: 'To read' }))
    expect(await screen.findByRole('button', { name: 'Delete book' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await waitFor(() => expect(document.title).toBe('Mine · Libravio'))
  }, 15_000)
})

describe('the browser tab', () => {
  it('namesThePage', () => {
    const book = (id: string) => (id === 'b1' ? 'Stoner' : undefined)
    const names: Record<string, string> = {
      '/': 'Library · Libravio',
      '/book/b1': 'Stoner · Libravio',
      '/book/b1/read': 'Stoner · Libravio',
      '/book/gone': 'Libravio',
      '/add': 'Add a book · Libravio',
      '/add/manual': 'Add a book · Libravio',
      '/releases': 'New books in Portugal · Libravio',
      '/community': 'Community · Libravio',
      '/community/clubs': 'Book clubs · Libravio',
      '/community/club/7': 'Book club · Libravio',
      '/community/person/p1': 'Community · Libravio',
      '/physical/shelf/s1/scan': 'Physical library · Libravio',
      '/brainshelf/play/2026-12-25/quiz': 'Brainshelf · Libravio',
      '/sign-in': 'Libravio',
    }
    for (const [path, title] of Object.entries(names)) expect(pageTitle(path, book)).toBe(title)
  })
})
