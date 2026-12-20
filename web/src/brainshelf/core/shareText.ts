import { FIRST_DAY } from './days'
import { KINDS, type Kind } from './kinds'
import type { DayView, PuzzleView, Status } from '../api/types'

export const GAME_URL = 'https://marioruidacosta.github.io/MyBooksNewGeneration/app/brainshelf'

/** The fixed pieces of the share text; same values as the Android strings.xml. */
export interface ShareLabels {
  title(number: number): string
  points(score: number): string
  streak(days: number): string
  link: string
  mark(status: Status): string
}

export const DEFAULT_SHARE_LABELS: ShareLabels = {
  title: (n) => `Brainshelf #${n}`,
  points: (s) => `${s} pts`,
  streak: (d) => `🔥${d}`,
  link: GAME_URL,
  mark: (status) => {
    switch (status) {
      case 'solved':
        return '✓'
      case 'failed':
        return '✗'
      case 'gave_up':
        return '➖'
      default:
        throw new Error('never shared')
    }
  },
}

/** Games newer than some stored days: a day generated before Books Quiz has none and still shares. */
const OPTIONAL: Kind[] = ['books_quiz']

const DAY_MS = 24 * 60 * 60 * 1000

/** Days since FIRST_DAY, counting it as 1, from the server's date. */
export function dayNumber(date: string): number {
  return Math.round((Date.parse(`${date}T00:00:00Z`) - Date.parse(`${FIRST_DAY}T00:00:00Z`)) / DAY_MS) + 1
}

/**
 * The text a player shares: number, one mark per puzzle, points, streak (signed-in only), link.
 * Marks are always in the fixed kind order, whatever order the server sent.
 * Null unless the five core puzzles (and Books Quiz, when the day has one) are present and finished, and for
 * practice days. Never carries answers or hints.
 */
export function shareText(day: DayView, streak: number | null, labels: ShareLabels): string | null {
  const ordered = KINDS.filter((kind) => !OPTIONAL.includes(kind) || day.puzzles.some((p) => p.kind === kind))
    .map((kind) => day.puzzles.find((p) => p.kind === kind))
  const finished: PuzzleView[] = []
  for (const p of ordered) {
    if (!p || p.attempt.practice || p.attempt.status === 'playing') return null
    finished.push(p)
  }
  const score = day.puzzles.reduce((sum, p) => sum + p.attempt.score, 0)
  const marks = finished.map((p) => labels.mark(p.attempt.status)).join('')
  const head = [
    labels.title(dayNumber(day.date)),
    marks,
    labels.points(score),
    streak != null ? labels.streak(streak) : null,
  ]
    .filter((s): s is string => s !== null)
    .join(' ')
  return head + '\n' + labels.link
}
