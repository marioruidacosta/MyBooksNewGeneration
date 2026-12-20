import { useCallback, useMemo, useState } from 'react'
import { GameError } from '../../api/play'
import type { ActionResult, AttemptView, DayView, PuzzleView } from '../../api/types'
import { verdictTone } from '../../arcade/arcadeContext'
import type { Feedback, Tone } from '../../arcade/arcadeContext'
import type { Kind } from '../../core/kinds'
import { useDay } from '../today/useDay'

/**
 * One puzzle of a day: loads the day through `useDay` (sign-in first), picks the puzzle of [kind], and keeps the
 * newest attempt the player's actions produced, with how the last verdict went. A reload from the server replaces it.
 * [day] is the loaded day with that newest attempt in it, for the finish screen's totals.
 */
export function usePuzzle(date: string, kind: Kind) {
  const { day: loadedDay, error, loading, refresh } = useDay(date)
  const [applied, setApplied] = useState<{ day: DayView; attempt: AttemptView; tone: Tone | null; n: number } | null>(null)

  const fresh = applied && applied.day === loadedDay ? applied : null
  const loaded = loadedDay?.puzzles.find((p) => p.kind === kind)
  const puzzle = useMemo<PuzzleView | null>(() => {
    if (!loaded) return null
    return fresh ? ({ ...loaded, attempt: fresh.attempt } as PuzzleView) : loaded
  }, [loaded, fresh])
  const day = useMemo<DayView | null>(
    () => loadedDay && puzzle ? { ...loadedDay, puzzles: loadedDay.puzzles.map((p) => (p.kind === kind ? puzzle : p)) } : loadedDay,
    [loadedDay, puzzle, kind],
  )

  const apply = useCallback(
    (result: ActionResult) => {
      if (loadedDay) setApplied((prev) => ({ day: loadedDay, attempt: result.attempt, tone: verdictTone(result.verdict), n: (prev?.n ?? 0) + 1 }))
    },
    [loadedDay],
  )

  const feedback = useMemo<Feedback | null>(() => (fresh?.tone ? { tone: fresh.tone, n: fresh.n } : null), [fresh])
  const missing = loadedDay && !loaded ? new GameError('NO_PUZZLE') : null
  return { puzzle, day, feedback, error: error ?? missing, loading, reload: refresh, apply }
}
