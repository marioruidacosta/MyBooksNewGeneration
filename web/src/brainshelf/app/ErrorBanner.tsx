import { useEffect, useRef } from 'react'
import type { GameError } from '../api/play'
import { errorMessage } from './errors'

/**
 * A retry message that sits above the content, so what the player typed stays on screen. It is announced at once
 * (role="alert", like every other error in the app) and scrolled into view: on First Line with the keyboard up, the
 * visible part of the page is only the search field and its results.
 */
export function ErrorBanner({ error, onRetry }: { error: GameError; onRetry: () => void }) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    ref.current?.scrollIntoView?.({ block: 'nearest' })
  }, [error])
  return (
    <div ref={ref} className="banner banner-error">
      <p role="alert">{errorMessage(error)}</p>
      <button type="button" className="btn" onClick={onRetry}>
        Try again
      </button>
    </div>
  )
}
