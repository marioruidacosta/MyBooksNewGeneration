import { useEffect, useRef } from 'react'

/**
 * Runs [callback] each time the page comes back to the front (an installed app is resumed, not reopened).
 * The latest callback runs; the listener is added once while [enabled].
 */
export function useOnVisible(callback: () => void, enabled = true): void {
  const latest = useRef(callback)
  useEffect(() => {
    latest.current = callback
  })
  useEffect(() => {
    if (!enabled) return
    const onChange = () => {
      if (document.visibilityState === 'visible') latest.current()
    }
    document.addEventListener('visibilitychange', onChange)
    return () => document.removeEventListener('visibilitychange', onChange)
  }, [enabled])
}
