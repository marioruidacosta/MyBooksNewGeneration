import type { SupabaseClient } from '@supabase/supabase-js'
import type { BoardRow, MyStats } from './types'

/** The board and the caller's numbers, from the brainshelf_ database functions on Libravio's project. */
export interface BoardApi {
  boardToday(limit?: number): Promise<BoardRow[]>
  boardAllTime(limit?: number): Promise<BoardRow[]>
  myStats(): Promise<MyStats | null>
}

type Row = Record<string, unknown>

const num = (v: unknown): number => {
  if (typeof v !== 'number') throw new Error('Unexpected board reply')
  return v
}
const str = (v: unknown): string => {
  if (typeof v !== 'string') throw new Error('Unexpected board reply')
  return v
}
const optNum = (v: unknown): number | null => (typeof v === 'number' ? v : null)
const rows = (body: unknown): Row[] => (Array.isArray(body) ? (body as Row[]) : [])

export function createBoard(client: SupabaseClient): BoardApi {
  async function rpc(fn: string, params?: Record<string, unknown>): Promise<unknown> {
    const { data, error } = await client.rpc(fn, params)
    if (error) throw error
    return data
  }
  const avatarUrl = (path: unknown) =>
    typeof path === 'string' && path ? client.storage.from('avatars').getPublicUrl(path).data.publicUrl : null
  const toRow = (o: Row): BoardRow => ({
    rank: num(o.rank),
    userId: str(o.user_id),
    username: str(o.username),
    displayName: str(o.display_name),
    avatarUrl: avatarUrl(o.avatar_path),
    score: num(o.score),
    streak: num(o.streak),
    isMe: o.is_me === true,
  })
  const board = async (fn: string, limit: number) => rows(await rpc(fn, { p_limit: limit })).map(toRow)
  return {
    boardToday: (limit = 50) => board('brainshelf_board_today', limit),
    boardAllTime: (limit = 50) => board('brainshelf_board_all_time', limit),
    async myStats() {
      const row = rows(await rpc('brainshelf_my_stats'))[0]
      if (!row) return null
      return {
        todayScore: optNum(row.today_score),
        total: num(row.total),
        currentStreak: num(row.current_streak),
        bestStreak: num(row.best_streak),
        todayRank: optNum(row.today_rank),
        allTimeRank: optNum(row.all_time_rank),
      }
    },
  }
}
