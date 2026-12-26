import { useCallback, useEffect, useRef, useState } from 'react'
import { CommunityError, communityMessage, type CommunityErrorKind } from './api'

/**
 * What [load] returned, kept current when [key] changes; a stale answer is ignored. A failure comes as its [message] and
 * its kind.
 */
export function useLoaded<T>(load: () => Promise<T>, key: string, message: (e: unknown) => string = communityMessage) {
  const [state, setState] = useState<{ key: string; data: T | null; error: string | null; kind: CommunityErrorKind | null; loading: boolean }>({
    key, data: null, error: null, kind: null, loading: true,
  })
  const [attempt, setAttempt] = useState(0)
  const latest = useRef(load)
  latest.current = load
  const explain = useRef(message)
  explain.current = message

  useEffect(() => {
    let live = true
    setState((s) => ({ key, data: s.key === key ? s.data : null, error: null, kind: null, loading: true }))
    latest.current().then(
      (data) => {
        if (live) setState({ key, data, error: null, kind: null, loading: false })
      },
      (e: unknown) => {
        const kind = e instanceof CommunityError ? e.kind : 'other'
        if (live) setState((s) => ({ key, data: s.key === key ? s.data : null, error: explain.current(e), kind, loading: false }))
      },
    )
    return () => {
      live = false
    }
  }, [key, attempt])

  const reload = useCallback(() => {
    // Loading from this very render on, so nobody reads the old answer as the new one.
    setState((s) => ({ ...s, loading: true }))
    setAttempt((n) => n + 1)
  }, [])
  const setData = useCallback((update: (data: T | null) => T | null) => {
    setState((s) => ({ ...s, data: update(s.data) }))
  }, [])
  const current = state.key === key ? state : { key, data: null, error: null, kind: null, loading: true }
  return { data: current.data, error: current.error, kind: current.kind, loading: current.loading, reload, setData }
}
