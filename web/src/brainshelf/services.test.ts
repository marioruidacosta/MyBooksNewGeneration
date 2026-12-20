import { describe, expect, it, vi } from 'vitest'
import { sessionToken } from './services'

/** Just the two auth calls the token needs. */
function fakeAuth(token: string | null, refreshed = 'fresh') {
  const refreshSession = vi.fn(() => Promise.resolve({ data: { session: { access_token: refreshed } }, error: null }))
  const getSession = vi.fn(() => Promise.resolve({ data: { session: token ? { access_token: token } : null }, error: null }))
  return { auth: { getSession, refreshSession }, refreshSession }
}

describe('Brainshelf session token', () => {
  it('usesTheLibravioSession', async () => {
    const { auth, refreshSession } = fakeAuth('t1')
    expect(await sessionToken(auth)(false)).toBe('t1')
    expect(refreshSession).not.toHaveBeenCalled()
  })

  it('refreshesWhenForcedAfterA401', async () => {
    const { auth, refreshSession } = fakeAuth('stale')
    expect(await sessionToken(auth)(true)).toBe('fresh')
    expect(refreshSession).toHaveBeenCalledOnce()
  })

  it('failsWithoutASession', async () => {
    await expect(sessionToken(fakeAuth(null).auth)(false)).rejects.toThrow('Not signed in')
  })
})
