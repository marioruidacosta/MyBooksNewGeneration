import { useCallback, useEffect, useRef, useState } from 'react'
import type { GameError } from '../../api/play'
import type { BoardRow } from '../../api/types'
import { toGameError } from '../../app/errors'
import { useBrainshelf } from '../../services'
import { useOnVisible } from '../../app/useOnVisible'
import { nextSetAt } from '../../core/days'

export type BoardTab = 'today' | 'all_time'

const MAX_TIMEOUT_MS = 2 ** 31 - 1
/** Past 00:00 UTC, so the server has the new day. */
const DAY_SLACK_MS = 2_000

/**
 * The board for the chosen tab. It reloads when the page comes back to the front and after 00:00 UTC on the
 * Today tab. Who is on it (community profiles the player may see, no blocked people) is the server's call.
 */
export function useBoard() {
  const { board, now } = useBrainshelf()
  const [tab, setTab] = useState<BoardTab>('today')
  const [rows, setRows] = useState<BoardRow[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<GameError | null>(null)
  const [dayTick, setDayTick] = useState(0)
  const tabRef = useRef(tab)
  const latest = useRef(0)

  const load = useCallback(
    async (which: BoardTab = tabRef.current) => {
      const id = ++latest.current
      setLoading(true)
      try {
        const next = which === 'today' ? await board.boardToday() : await board.boardAllTime()
        if (id !== latest.current) return
        setRows(next)
        setError(null)
      } catch (e) {
        if (id === latest.current) setError(toGameError(e))
      } finally {
        if (id === latest.current) setLoading(false)
      }
    },
    [board],
  )

  useEffect(() => {
    void load()
  }, [load])

  useOnVisible(() => void load())

  useEffect(() => {
    if (tab !== 'today') return
    const wait = nextSetAt(now()).getTime() + DAY_SLACK_MS - now().getTime()
    const timer = setTimeout(() => {
      void load()
      setDayTick((t) => t + 1)
    }, Math.min(Math.max(wait, 0), MAX_TIMEOUT_MS))
    return () => clearTimeout(timer)
  }, [tab, dayTick, now, load])

  const selectTab = useCallback(
    (next: BoardTab) => {
      if (next === tabRef.current) return
      tabRef.current = next
      setTab(next)
      setRows([])
      setError(null)
      void load(next)
    },
    [load],
  )

  return { tab, rows, loading, error, selectTab, reload: load }
}
