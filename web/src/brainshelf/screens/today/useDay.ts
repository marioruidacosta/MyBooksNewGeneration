import { useCallback, useEffect, useRef, useState } from 'react'
import type { GameError } from '../../api/play'
import type { DayView } from '../../api/types'
import { toGameError } from '../../app/errors'
import { useBrainshelf } from '../../services'

/** One past day, for Practice. */
export function useDay(date: string) {
  const { play } = useBrainshelf()
  const [day, setDay] = useState<DayView | null>(null)
  const [error, setError] = useState<GameError | null>(null)
  const [loading, setLoading] = useState(true)
  /** Only the newest request may change the screen (a quick date change or a second Retry). */
  const latest = useRef(0)

  const load = useCallback(async () => {
    const mine = ++latest.current
    setLoading(true)
    try {
      const loaded = await play.day(date)
      if (mine !== latest.current) return
      setDay(loaded)
      setError(null)
    } catch (e) {
      if (mine === latest.current) setError(toGameError(e))
    } finally {
      if (mine === latest.current) setLoading(false)
    }
  }, [play, date])

  useEffect(() => {
    const requests = latest
    setDay(null)
    void load()
    return () => {
      requests.current++
    }
  }, [load])

  return { day, error, loading, refresh: load }
}
