import type { PuzzleView } from '../../api/types'
import { KINDS } from '../../core/kinds'

/** Same as `MAX_WRONG_TRIES` in GlyphViewModel.kt. */
const MAX_WRONG_TRIES = 5

export interface Chip { label: string; playable: boolean }

export function puzzleChip(puzzle: PuzzleView): Chip {
  const { attempt } = puzzle
  switch (attempt.status) {
    case 'solved':
      return { label: 'Solved', playable: false }
    case 'failed':
      return { label: 'Not solved', playable: false }
    case 'gave_up':
      return { label: 'Gave up', playable: false }
    case 'playing': {
      if (puzzle.kind === 'books_quiz') {
        const done = attempt.quiz?.answered.length ?? 0
        if (done === 0 && !attempt.quiz?.current) return { label: 'Play', playable: true }
        return { label: `Continue · ${done} of ${puzzle.public.count} done`, playable: true }
      }
      const wrong = attempt.wrongTries ?? 0
      const started = (attempt.tests?.length ?? 0) > 0 || wrong > 0 || attempt.hintUsed
      if (!started) return { label: 'Play', playable: true }
      if (puzzle.kind === 'glyph' && wrong > 0) {
        return { label: `Continue · ${Math.max(0, MAX_WRONG_TRIES - wrong)} left`, playable: true }
      }
      return { label: 'Continue', playable: true }
    }
  }
}

/** The puzzles in the fixed kind order, whatever order the server sent. */
export function inKindOrder(puzzles: PuzzleView[]): PuzzleView[] {
  return KINDS.flatMap((kind) => puzzles.filter((p) => p.kind === kind))
}
