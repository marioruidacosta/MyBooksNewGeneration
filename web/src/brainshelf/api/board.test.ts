import { describe, expect, it } from 'vitest'
import type { SupabaseClient } from '@supabase/supabase-js'
import { createBoard } from './board'

/** A client whose rpc answers from [replies] by function name and whose avatars bucket gives public URLs. */
function fakeClient(replies: Record<string, unknown>) {
  const calls: { fn: string; params: unknown }[] = []
  const client = {
    rpc: (fn: string, params?: unknown) => {
      calls.push({ fn, params })
      return Promise.resolve({ data: replies[fn] ?? null, error: null })
    },
    storage: {
      from: (bucket: string) => ({
        getPublicUrl: (path: string) => ({ data: { publicUrl: `https://x.supabase.co/storage/v1/object/public/${bucket}/${path}` } }),
      }),
    },
  } as unknown as SupabaseClient
  return { client, calls }
}

const row = {
  rank: 1, user_id: 'u1', username: 'ana', display_name: 'Ana', avatar_path: 'u1/a.jpg', score: 80, streak: 3, is_me: true,
}

describe('Brainshelf board', () => {
  it('rowsMapAvatarPathToPublicUrl', async () => {
    const { client, calls } = fakeClient({ brainshelf_board_today: [row, { ...row, user_id: 'u2', avatar_path: null, is_me: false }] })
    const rows = await createBoard(client).boardToday()
    expect(calls).toEqual([{ fn: 'brainshelf_board_today', params: { p_limit: 50 } }])
    expect(rows[0]).toEqual({
      rank: 1, userId: 'u1', username: 'ana', displayName: 'Ana',
      avatarUrl: 'https://x.supabase.co/storage/v1/object/public/avatars/u1/a.jpg', score: 80, streak: 3, isMe: true,
    })
    expect(rows[1].avatarUrl).toBeNull()
  })

  it('allTimeCallsItsOwnFunction', async () => {
    const { client, calls } = fakeClient({ brainshelf_board_all_time: [] })
    expect(await createBoard(client).boardAllTime(10)).toEqual([])
    expect(calls[0]).toEqual({ fn: 'brainshelf_board_all_time', params: { p_limit: 10 } })
  })

  it('profilelessCallerGetsEmptyBoardAndStats', async () => {
    const { client } = fakeClient({
      brainshelf_board_today: [],
      brainshelf_my_stats: [{ today_score: 40, total: 120, current_streak: 1, best_streak: 2, today_rank: null, all_time_rank: null }],
    })
    const board = createBoard(client)
    expect(await board.boardToday()).toEqual([])
    expect(await board.myStats()).toEqual({
      todayScore: 40, total: 120, currentStreak: 1, bestStreak: 2, todayRank: null, allTimeRank: null,
    })
  })
})
