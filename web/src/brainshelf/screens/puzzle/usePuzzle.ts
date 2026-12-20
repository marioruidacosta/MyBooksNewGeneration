import { useCallback, useMemo, useState } from 'react'
import { GameError } from '../../api/play'
import type { ActionResult, AttemptView, DayView, PuzzleView } from '../../api/types'
import type { Kind } from '../../core/kinds'
import { useDay } from '../today/useDay'

/**
 * One puzzle of a day: loads the day through `useDay` (sign-in first), picks the puzzle of [kind], and keeps the
 * newest attempt the player's actions produced. A reload from the server replaces it.
 */
export function usePuzzle(date: string, kind: Kind) {
  const { day, error, loading, refresh } = useDay(date)
  const [applied, setApplied] = useState<{ day: DayView; attempt: AttemptView } | null>(null)

  const loaded = day?.puzzles.find((p) => p.kind === kind)
  const puzzle = useMemo<PuzzleView | null>(() => {
    if (!loaded) return null
    return applied && applied.day === day ? ({ ...loaded, attempt: applied.attempt } as PuzzleView) : loaded
  }, [loaded, applied, day])

  const apply = useCallback(
    (result: ActionResult) => {
      if (day) setApplied({ day, attempt: result.attempt })
    },
    [day],
  )

  const missing = day && !loaded ? new GameError('NO_PUZZLE') : null
  return { puzzle, error: error ?? missing, loading, reload: refresh, apply }
}
