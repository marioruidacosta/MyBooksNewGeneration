import { useCallback, useEffect, useRef, useState } from 'react'
import type { GameError } from '../../api/play'
import type { PuzzleView } from '../../api/types'
import { toGameError } from '../../app/errors'
import { useBrainshelf } from '../../services'
import { useOnVisible } from '../../app/useOnVisible'
import { nextSetAt, todayUtc } from '../../core/days'

export interface TodayState {
  date: string | null
  puzzles: PuzzleView[]
  streak: number | null
  nextAt: Date | null
  loading: boolean
  error: GameError | null
}

const EMPTY: TodayState = { date: null, puzzles: [], streak: null, nextAt: null, loading: true, error: null }

const TICK_MS = 5_000
const STALE_RETRY_MS = 10_000
const ERROR_RETRY_MS = 60_000

/**
 * Today's day from the server. It reloads when the page comes back to the front (an installed iPhone app
 * resumes with yesterday's day still showing), when the UTC date moves on, and a while after a failure.
 */
export function useToday() {
  const { play, board, now } = useBrainshelf()
  const [state, setState] = useState<TodayState>(EMPTY)
  const latest = useRef(state)
  const loading = useRef(false)
  const lastTry = useRef(0)
  const alive = useRef(true)

  const commit = useCallback((next: (s: TodayState) => TodayState) => {
    latest.current = next(latest.current)
    setState(latest.current)
  }, [])

  const load = useCallback(async () => {
    if (loading.current) return
    loading.current = true
    lastTry.current = now().getTime()
    commit((s) => ({ ...s, loading: true }))
    try {
      const day = await play.today()
      if (!alive.current) return
      commit((s) => ({
        date: day.date,
        puzzles: day.puzzles,
        streak: s.date === day.date ? s.streak : null,
        nextAt: nextSetAt(now()),
        loading: false,
        error: null,
      }))
      // Beside the load, so a slow stats call never delays the cards.
      board
        .myStats()
        .then((stats) => stats?.currentStreak ?? null)
        .catch(() => null)
        .then((streak) => {
          if (alive.current && latest.current.date === day.date) commit((s) => ({ ...s, streak }))
        })
    } catch (e) {
      if (!alive.current) return
      // Yesterday's puzzles must not stay on screen after midnight; a blip on the same day keeps them.
      const sameDay = latest.current.date === todayUtc(now())
      commit((s) => ({ ...(sameDay ? s : EMPTY), loading: false, error: toGameError(e) }))
    } finally {
      loading.current = false
    }
  }, [board, play, now, commit])

  useEffect(() => {
    alive.current = true
    void load()
    const tick = setInterval(() => {
      if (loading.current) return
      const { date, error } = latest.current
      const stale = date !== null && date !== todayUtc(now())
      const wait = stale ? STALE_RETRY_MS : error ? ERROR_RETRY_MS : null
      if (wait !== null && now().getTime() - lastTry.current >= wait) void load()
    }, TICK_MS)
    return () => {
      alive.current = false
      clearInterval(tick)
    }
  }, [load, now])

  useOnVisible(() => void load())

  return { ...state, refresh: load }
}
