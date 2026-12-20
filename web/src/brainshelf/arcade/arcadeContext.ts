import { createContext } from 'react'
import type { Verdict } from '../api/types'
import type { Kind } from '../core/kinds'

/** What a finished game's FinishScreen needs from the rest of the day. */
export interface FinishInfo {
  todayScore: number
  dayMax: number
  /** "Today", or "Practice" on a past day. */
  label: string
  /** The next unplayed game of the day, if any. */
  next: Kind | null
  onNext: (kind: Kind) => void
  onBoard: () => void
}

export type Tone = 'right' | 'wrong'

/** How the last action went; [n] counts actions so the same tone twice in a row still replays its motion. */
export interface Feedback { tone: Tone; n: number }

export interface ArcadeState { finish: FinishInfo | null; feedback: Feedback | null }

/** Set by PuzzleRoute around a game: its finish info and the last verdict's feedback. */
export const ArcadeContext = createContext<ArcadeState>({ finish: null, feedback: null })

/** Right or wrong for a verdict that judges the player's answer; null for one that only reports (a tested item, a question). */
export function verdictTone(verdict: Verdict | null): Tone | null {
  switch (verdict?.type) {
    case 'correct':
    case 'shelf':
    case 'quiz_result':
      return verdict.correct ? 'right' : 'wrong'
    case 'chain':
      return verdict.ok ? 'right' : 'wrong'
    case 'link':
      return verdict.result === 'valid' ? 'right' : 'wrong'
    default:
      return null
  }
}
