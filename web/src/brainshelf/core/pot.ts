import type { PuzzleView } from '../api/types'

// Mirrors supabase/functions/_shared/brainshelf/engine/score.ts (pot.test.ts pins the engine's numbers).
const HINT_FACTOR = 0.7
const FREE_TESTS = 3
const GLYPH_TRIES = 5
const FIRST_LINE_GUESSES = 6
const SHELF_TRIES = 4
const QUIZ_RIGHT = 20
const QUIZ_RIGHT_HINTED = 10

const hinted = (base: number, hintUsed: boolean) => Math.round(hintUsed ? base * HINT_FACTOR : base)

/** Stars for a game score: three from 90, two from 60, one for any points. */
export function starsFor(score: number): 0 | 1 | 2 | 3 {
  if (score >= 90) return 3
  if (score >= 60) return 2
  return score > 0 ? 1 : 0
}

/** The best score still reachable in this game, by its own rules; a finished game keeps its score. */
export function potFor(p: PuzzleView): number {
  const a = p.attempt
  if (a.status !== 'playing') return a.score
  switch (p.kind) {
    case 'secret_rule':
      return hinted(Math.max(40, 100 - 5 * Math.max(0, (a.tests?.length ?? 0) - FREE_TESTS)), a.hintUsed)
    case 'glyph':
      return hinted(Math.max(20, 100 - 20 * (a.wrongTries ?? 0)), a.hintUsed)
    case 'bridge':
      return hinted(100, a.hintUsed)
    case 'first_line':
      return hinted(Math.max(25, 100 - 15 * (a.guesses?.length ?? 0)), a.hintUsed)
    case 'shelf_order':
      return hinted(Math.max(40, 120 - 20 * ((a.tries?.length ?? 0) + 1)), a.hintUsed)
    case 'books_quiz': {
      const answered = a.quiz?.answered ?? []
      const current = a.quiz?.current ?? null
      const won = answered.reduce((sum, q) => sum + (q.correct ? (q.hinted ? QUIZ_RIGHT_HINTED : QUIZ_RIGHT) : 0), 0)
      const open = current ? (current.removed.length > 0 ? QUIZ_RIGHT_HINTED : QUIZ_RIGHT) : 0
      const unseen = Math.max(0, p.public.count - answered.length - (current ? 1 : 0))
      return Math.min(100, won + open + unseen * QUIZ_RIGHT)
    }
  }
}

export interface Lives { left: number; total: number; label: string }

const lives = (left: number, total: number, what: string): Lives => {
  const l = Math.max(0, left)
  return { left: l, total, label: `${l} of ${total} ${what} left` }
}

/** The tries a game allows, as lives; null for Bridge (the chain shows its limit) and Books Quiz (the timer does). */
export function livesFor(p: PuzzleView): Lives | null {
  const a = p.attempt
  switch (p.kind) {
    case 'secret_rule':
      return lives(FREE_TESTS - (a.tests?.length ?? 0), FREE_TESTS, 'free tests')
    case 'glyph':
      return lives(GLYPH_TRIES - (a.wrongTries ?? 0), GLYPH_TRIES, 'tries')
    case 'first_line':
      return lives(FIRST_LINE_GUESSES - (a.guesses?.length ?? 0), FIRST_LINE_GUESSES, 'guesses')
    case 'shelf_order':
      return lives(SHELF_TRIES - (a.tries?.length ?? 0), SHELF_TRIES, 'tries')
    case 'bridge':
    case 'books_quiz':
      return null
  }
}
