import type { DayView } from '../api/types'
import { KINDS, type Kind } from './kinds'

/** The most a day can score: 100 per puzzle it holds (500 on a day stored before Books Quiz). */
export const dayMax = (day: DayView): number => 100 * day.puzzles.length

/** The first puzzle still being played, in the fixed kind order; null when all are done. */
export function nextToPlay(day: DayView): Kind | null {
  return KINDS.find((k) => day.puzzles.some((p) => p.kind === k && p.attempt.status === 'playing')) ?? null
}
