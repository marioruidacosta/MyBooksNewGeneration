import 'fake-indexeddb/auto'
import { IDBFactory } from 'fake-indexeddb'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

type Listener = (event: string, session: unknown) => void
const h = vi.hoisted(() => ({
  listeners: [] as Array<(e: string, s: unknown) => void>,
  signedIn: false,
  person: { data: [{ display_name: 'Ana', avatar_path: null, state: 'new' }], error: null } as unknown,
}))

vi.mock('./supabase', () => {
  const user = { id: 'u1', email: 'rui@example.com' }
  const nothing = () => Promise.resolve({ data: null, error: null })
  return {
    supabase: {
      auth: {
        getSession: () => Promise.resolve({ data: { session: h.signedIn ? { user } : null }, error: null }),
        onAuthStateChange: (cb: Listener) => {
          h.listeners.push(cb)
          return { data: { subscription: { unsubscribe: () => {} } } }
        },
        signInWithOtp: () => Promise.resolve({ data: {}, error: null }),
        verifyOtp: () => {
          h.listeners.forEach((cb) => cb('SIGNED_IN', { user }))
          return Promise.resolve({ data: {}, error: null })
        },
      },
      rpc: (name: string) => (name === 'friend_link_person' ? Promise.resolve(h.person) : nothing()),
      from: () => ({ select: () => ({ eq: () => ({ maybeSingle: nothing }) }) }),
      storage: {},
    },
  }
})

import { App } from './App'
import { rowKey, type SyncApi } from './sync/api'

const api: SyncApi = {
  pull: async () => ({ rows: [], last: 0 }),
  push: async (changes) => ({ applied: changes.map((c) => rowKey(c.table, c.id)), rejected: [] }),
  onPing: () => () => {},
}

beforeEach(() => {
  globalThis.indexedDB = new IDBFactory()
  window.localStorage.clear()
  h.signedIn = false
  h.person = { data: [{ display_name: 'Ana', avatar_path: null, state: 'new' }], error: null }
  window.history.pushState({}, '', '/MyBooksNewGeneration/app/invite/k7Qm2vRtAb12')
})

describe('an invitation link', () => {
  it('aGuestSignsInAndIsAskedOverTheirNewLibrary', async () => {
    const user = userEvent.setup({ delay: null })
    render(<App createApi={() => api} />)
    expect(await screen.findByRole('heading', { name: 'Ana invited you to Libravio' })).toBeInTheDocument()
    expect(document.title).toBe('Invitation · Libravio')
    await user.type(screen.getByLabelText('Email'), 'rui@example.com')
    await user.click(screen.getByRole('button', { name: 'Send code' }))
    await user.type(await screen.findByLabelText('Code'), '123456')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('dialog', { name: 'Ana invited you. Be friends?' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Not now' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(window.location.pathname).toBe('/MyBooksNewGeneration/app/')
    expect(await screen.findByRole('heading', { name: 'Library' })).toBeInTheDocument()
  })

  it('aLinkThatEndedLeavesAnOrdinarySignIn', async () => {
    h.person = { data: [], error: null }
    render(<App createApi={() => api} />)
    expect(await screen.findByText('This invitation no longer works. Ask your friend for a new link.')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
  })

  it('withoutTheNameItIsStillAnInvitation', async () => {
    h.person = { data: null, error: { message: 'Failed to fetch' } }
    render(<App createApi={() => api} />)
    expect(await screen.findByRole('heading', { name: "You're invited to Libravio" })).toBeInTheDocument()
    expect(screen.getByText('Keep your books, and see what your friends are reading. Free, with only an email.')).toBeInTheDocument()
  })
})
