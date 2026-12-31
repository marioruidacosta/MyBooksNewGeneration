import { describe, expect, it, vi } from 'vitest'
import { createCommunityApi } from './api'

type Client = Parameters<typeof createCommunityApi>[0]
type Failing = 'list' | 'remove' | 'unused' | null

/** The server: files by bucket, what my_unused_shared_covers lists, and every call in order. */
function server(files: Record<string, string[]>, unused: string[] = [], failing: Failing = null) {
  const calls: string[] = []
  const row = { id: 'me', username: 'ana', display_name: 'Ana', avatar_path: null, share_activity: false }
  const query = { select: () => query, eq: () => query, single: async () => ({ data: row, error: null }), maybeSingle: async () => ({ data: row, error: null }) }
  const client = {
    from: () => query,
    rpc: async (fn: string) => {
      calls.push(fn)
      if (fn !== 'my_unused_shared_covers') return { data: null, error: null }
      return failing === 'unused' ? { data: null, error: { message: 'no such function', code: 'PGRST202' } } : { data: unused, error: null }
    },
    storage: {
      from: (bucket: string) => ({
        getPublicUrl: (p: string) => ({ data: { publicUrl: p } }),
        list: async (_folder: string, { limit, offset }: { limit: number; offset: number }) =>
          failing === 'list' && bucket === 'shared-covers'
            ? { data: null, error: { message: 'Failed to fetch' } }
            : { data: (files[bucket] ?? []).slice(offset, offset + limit).map((name) => ({ name })), error: null },
        remove: async (paths: string[]) => {
          calls.push(`remove ${paths.length} ${bucket} ${paths[0]}`)
          return { error: failing === 'remove' ? { message: 'Failed to fetch' } : null }
        },
      }),
    },
  } as unknown as Client
  return { api: createCommunityApi(client, 'me'), calls }
}

const names = (n: number) => Array.from({ length: n }, (_, i) => `b${i}.jpg`)

describe('the public copies of cover photos', () => {
  it('deletingTheAccountRemovesThePublicCopiesToo', async () => {
    const { api, calls } = server({ covers: names(1), 'shared-covers': names(103) })
    await api.deleteAccount()
    expect(calls).toEqual([
      'remove 100 shared-covers me/b0.jpg', 'remove 3 shared-covers me/b100.jpg', 'remove 1 covers me/b0.jpg', 'delete_my_account',
    ])
  })

  it('theAccountStaysWhenItsPublicCopiesCannotBeRemoved', async () => {
    for (const failing of ['list', 'remove'] as const) {
      const { api, calls } = server({ covers: names(1), 'shared-covers': names(1) }, [], failing)
      await expect(api.deleteAccount()).rejects.toMatchObject({ kind: 'offline' })
      expect(calls).not.toContain('delete_my_account')
      // Nor are the reader's own photos gone then.
      expect(calls.filter((c) => c.includes(' covers '))).toEqual([])
    }
  })

  it('turningSharingOffRemovesThePublicCopies', async () => {
    const { api, calls } = server({}, names(120).map((n) => `me/${n}`))
    expect((await api.setShareActivity(false)).shareActivity).toBe(false)
    expect(calls).toEqual([
      'set_share_activity', 'my_unused_shared_covers', 'remove 100 shared-covers me/b0.jpg', 'remove 20 shared-covers me/b100.jpg',
    ])
  })

  it('turningSharingOnRemovesNothing', async () => {
    const { api, calls } = server({}, ['me/b0.jpg'])
    await api.setShareActivity(true)
    expect(calls).toEqual(['set_share_activity'])
  })

  it('sharingStaysOffWhenTheCopiesCannotBeRemoved', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    for (const failing of ['unused', 'remove'] as const) {
      const { api } = server({}, ['me/b0.jpg'], failing)
      expect((await api.setShareActivity(false)).shareActivity).toBe(false)
    }
    warn.mockRestore()
  })

  it('copiesLeftBehindAreRemovedAtTheNextStart', async () => {
    const { api, calls } = server({}, ['me/b0.jpg'])
    await api.removeUnusedCopies()
    expect(calls).toEqual(['my_unused_shared_covers', 'remove 1 shared-covers me/b0.jpg'])
    const none = server({})
    await none.api.removeUnusedCopies()
    expect(none.calls).toEqual(['my_unused_shared_covers'])
  })
})
