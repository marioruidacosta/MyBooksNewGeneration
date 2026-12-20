import { useCallback, useRef, useState } from 'react'
import type { GameError } from '../api/play'
import { toGameError } from './errors'

/**
 * A busy guard for one player action. While a call is in flight, further `run` calls do nothing and return
 * undefined. A failure becomes `error` (the caller keeps its own input) and `run` returns undefined too.
 */
export function useAction() {
  const inFlight = useRef(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<GameError | null>(null)

  const run = useCallback(async <T,>(action: () => Promise<T>): Promise<T | undefined> => {
    if (inFlight.current) return undefined
    inFlight.current = true
    setBusy(true)
    setError(null)
    try {
      return await action()
    } catch (e) {
      setError(toGameError(e))
      return undefined
    } finally {
      inFlight.current = false
      setBusy(false)
    }
  }, [])

  const clearError = useCallback(() => setError(null), [])
  return { busy, error, run, clearError }
}
