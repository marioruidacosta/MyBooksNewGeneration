import { useMemo, useState } from 'react'
import type { ActionResult, BookChoice } from '../../api/types'
import { useBrainshelf } from '../../services'
import { filterBooks } from '../../core/bookSearch'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { usePuzzleActions } from '../puzzle/usePuzzleActions'

/** Guesses in total; mirrors the server's MAX_FIRST_LINE_GUESSES. */
export const FIRST_LINE_GUESSES = 6

/**
 * The First Line screen state: the typed query, the book awaiting confirmation, and the results (open books only).
 * The query survives a failed call and is cleared after a wrong guess or a finish.
 */
export function useFirstLine({ date, puzzle, apply, reload }: PuzzleScreenProps<'first_line'>) {
  const { play } = useBrainshelf()
  const { busy, error, act, inputChanged, onHint, onGiveUp, onRetry } = usePuzzleActions(date, 'first_line', apply, reload)
  const [query, setQueryState] = useState('')
  const [pending, setPending] = useState<BookChoice | null>(null)

  const { choices } = puzzle.public
  const wrongIds = useMemo(() => puzzle.attempt.guesses ?? [], [puzzle.attempt.guesses])
  const playing = puzzle.attempt.status === 'playing'
  const guessesLeft = Math.max(FIRST_LINE_GUESSES - wrongIds.length, 0)
  const results = useMemo(() => {
    if (!playing) return []
    const guessed = new Set(wrongIds)
    return filterBooks(choices.filter((c) => !guessed.has(c.id)), query)
  }, [playing, wrongIds, choices, query])
  const canGuess = playing && !busy

  const setQuery = (text: string) => {
    if (busy) return
    // The player moved on: do not offer to replay the old guess.
    inputChanged()
    setQueryState(text)
  }

  const guess = (book: BookChoice) => {
    setPending(null)
    if (!canGuess) return
    void act(async () => {
      const result: ActionResult = await play.firstLineGuess(date, book.id)
      apply(result)
      const wrongGuess = result.verdict?.type === 'correct' && !result.verdict.correct
      if (wrongGuess || result.attempt.status !== 'playing') setQueryState('')
    })
  }

  const wrongGuesses = wrongIds.map((id) => ({ id, title: choices.find((c) => c.id === id)?.title ?? 'Unknown book' }))

  return {
    busy, error, onHint, onGiveUp, onRetry,
    // A book awaiting confirmation is dropped once the attempt is over (a reload or another device finished it).
    query, setQuery, results, pending: playing ? pending : null, canGuess, playing, guessesLeft, wrongGuesses,
    ask: (book: BookChoice) => canGuess && setPending(book),
    cancel: () => setPending(null),
    guess,
  }
}
