import { useCallback, useRef } from 'react'
import type { ActionResult } from '../../api/types'
import { useAction } from '../../app/useAction'
import { useBrainshelf } from '../../services'
import type { Kind } from '../../core/kinds'

/**
 * The player actions every puzzle screen shares. Everything goes through one busy guard (`act`), including Hint and
 * Give up. `onRetry` repeats the last failed action; when the attempt is already over on the server it reloads instead, and an
 * invalid item is dropped, not resent.
 *
 * Every edit of the player's input must call `inputChanged`: the error banner goes away and Retry forgets the old call,
 * so Retry never sends an input that is no longer on screen. The next Check sends what the player sees.
 */
export function usePuzzleActions(date: string, kind: Kind, apply: (result: ActionResult) => void, reload: () => void) {
  const { play } = useBrainshelf()
  const { busy, error, run, clearError } = useAction()
  const last = useRef<(() => Promise<unknown>) | null>(null)

  const act = useCallback(
    <T,>(action: () => Promise<T>) =>
      run(() => {
        last.current = action
        return action()
      }),
    [run],
  )

  /** Called inside an action: if the action fails after this point, Retry runs [retry] instead of the whole action. */
  const retryAs = useCallback((retry: () => Promise<unknown>) => {
    last.current = retry
  }, [])

  const inputChanged = useCallback(() => {
    if (error && error.code !== 'FINISHED') clearError()
    last.current = null
  }, [error, clearError])

  const onHint = useCallback(() => void act(async () => apply(await play.hint(date, kind))), [act, apply, play, date, kind])
  const onGiveUp = useCallback(() => void act(async () => apply(await play.giveUp(date, kind))), [act, apply, play, date, kind])

  const onRetry = useCallback(() => {
    if (error?.code === 'FINISHED') {
      clearError()
      reload()
    } else if (error?.code === 'INVALID_ITEM') {
      // The server refused the item itself; sending it again would fail the same way.
      clearError()
    } else if (last.current) {
      void run(last.current)
    } else {
      clearError()
    }
  }, [error, clearError, reload, run])

  return { busy, error, act, retryAs, inputChanged, onHint, onGiveUp, onRetry, clearError }
}
