import { useEffect, useState } from 'react'
import { useBrainshelf } from '../../services'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { usePuzzleActions } from '../puzzle/usePuzzleActions'

/** Seconds a question stays open (QUIZ_SECONDS in brainshelf-play); the server adds its own grace. */
export const QUIZ_SECONDS = 20

/**
 * Books Quiz play: the open question with a local countdown that starts from the server's `secondsLeft` (so a reload
 * mid-question resumes, not restarts), the last answered question for the result view, and the combo count.
 * At 0 the client sends nothing: the next server call records the timeout.
 */
export function useQuiz({ date, puzzle, apply, reload }: PuzzleScreenProps<'books_quiz'>) {
  const { play } = useBrainshelf()
  const actions = usePuzzleActions(date, 'books_quiz', apply, reload)
  const { act, busy } = actions
  const { answered, current } = puzzle.attempt.quiz ?? { answered: [], current: null }
  const playing = puzzle.attempt.status === 'playing'
  /** When the open question's time ends, by this device's clock. */
  const [clock, setClock] = useState(() => (current ? { index: current.index, at: Date.now() + current.secondsLeft * 1000 } : null))
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    if (!current) return
    const id = setInterval(() => setNow(Date.now()), 250)
    return () => clearInterval(id)
  }, [current])

  const secondsLeft = !current
    ? 0
    : clock?.index === current.index
      ? Math.min(QUIZ_SECONDS, Math.max(0, Math.ceil((clock.at - now) / 1000)))
      : current.secondsLeft
  const timeUp = current !== null && secondsLeft === 0

  const next = () => {
    if (busy) return
    void act(async () => {
      const result = await play.quizNext(date)
      if (result.verdict?.type === 'quiz_question') {
        const t = Date.now()
        setClock({ index: result.verdict.question.index, at: t + result.verdict.question.secondsLeft * 1000 })
        setNow(t)
      }
      apply(result)
    })
  }
  const answer = (choice: number) => {
    if (!current || timeUp || busy) return
    void act(async () => apply(await play.quizAnswer(date, current.index, choice)))
  }
  const fiftyFifty = () => {
    if (!current || timeUp || busy) return
    void act(async () => apply(await play.hint(date, 'books_quiz')))
  }

  let combo = 0
  for (let i = answered.length - 1; i >= 0 && answered[i].correct; i--) combo++

  return {
    ...actions,
    playing,
    answered,
    current,
    last: !current && answered.length > 0 ? answered[answered.length - 1] : null,
    secondsLeft,
    timeUp,
    combo,
    next,
    answer,
    fiftyFifty,
  }
}
