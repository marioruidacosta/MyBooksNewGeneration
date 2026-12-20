import { PuzzleChrome } from '../../app/PuzzleChrome'
import { useMotion } from '../../arcade/motion'
import { PowerUp } from '../../arcade/PowerUp'
import type { PuzzleScreenProps } from '../puzzle/puzzleProps'
import { QUIZ_SECONDS, useQuiz } from './useQuiz'

const BADGES = ['A', 'B', 'C', 'D']

/** The countdown ring; decorative, screen readers hear the time at 10 s and 5 s instead. */
function Timer({ seconds }: { seconds: number }) {
  const share = seconds / QUIZ_SECONDS
  return (
    <span className={seconds <= 5 ? 'bs-timer bs-timer--low' : 'bs-timer'} aria-hidden="true">
      <svg viewBox="0 0 36 36" width="44" height="44">
        <circle cx="18" cy="18" r="15.9" className="bs-timer__track" />
        <circle cx="18" cy="18" r="15.9" className="bs-timer__fill" strokeDasharray={`${share * 100} 100`} />
      </svg>
      <span className="bs-timer__n">{seconds}</span>
    </span>
  )
}

function announcement(seconds: number): string {
  if (seconds > 0 && seconds <= 5) return '5 seconds left'
  if (seconds > 0 && seconds <= 10) return '10 seconds left'
  return ''
}

export function QuizScreen(props: PuzzleScreenProps<'books_quiz'>) {
  const { date, puzzle } = props
  const q = useQuiz(props)
  const motion = useMotion()
  const count = puzzle.public.count
  const step = Math.min(count, q.last ? q.answered.length : q.answered.length + 1)
  const canFiftyFifty = q.current !== null && !q.timeUp && q.current.removed.length === 0

  return (
    <PuzzleChrome
      kind="books_quiz"
      puzzle={puzzle}
      date={date}
      busy={q.busy}
      error={q.error}
      onHint={q.fiftyFifty}
      onGiveUp={q.onGiveUp}
      onRetry={q.onRetry}
      topRight={q.current ? <Timer seconds={q.secondsLeft} /> : undefined}
      power={canFiftyFifty ? <PowerUp label="50:50" cost="−50%" description="Removes two wrong answers and halves this question's points." disabled={q.busy} onClick={q.fiftyFifty} /> : null}
    >
      <ol className="bs-steps" aria-label={`Question ${step} of ${count}`}>
        {Array.from({ length: count }, (_, i) => {
          const done = q.answered[i]
          const now = !done && i === q.answered.length && q.playing
          const cls = done ? (done.correct ? 'is-right' : 'is-wrong') : now ? `is-now${motion ? ' bs-pulse' : ''}` : ''
          return <li key={i} className={cls} aria-hidden="true" />
        })}
      </ol>
      {q.playing && q.combo >= 2 && (
        <p className="bs-combo">
          <span aria-hidden="true">🔥 </span>
          <span>{`${q.combo} in a row`}</span>
        </p>
      )}

      {q.playing && !q.current && !q.last && (
        <div className="bs-panel bs-question">
          <p>{`${count} questions about books, ${QUIZ_SECONDS} seconds each. The clock starts when you tap Start.`}</p>
          <button type="button" className="bs-b3 bs-b3--gold" disabled={q.busy} onClick={q.next}>Start</button>
        </div>
      )}

      {q.current && (
        <>
          <div className="bs-panel bs-question">
            <p className="bs-label">{`Question ${q.current.index + 1}`}</p>
            <h2>{q.current.prompt}</h2>
          </div>
          <div className="bs-answers">
            {q.current.choices.map((choice, i) =>
              q.current!.removed.includes(i) ? null : (
                <button key={i} type="button" className="bs-answer" disabled={q.busy || q.timeUp} onClick={() => q.answer(i)}>
                  <span className="bs-answer__badge" aria-hidden="true">{BADGES[i]}</span>
                  <span>{choice}</span>
                </button>
              ),
            )}
          </div>
          {q.timeUp && (
            <>
              <p className="bs-timeup">Time's up</p>
              <button type="button" className="bs-b3" disabled={q.busy} onClick={q.next}>Next</button>
            </>
          )}
        </>
      )}

      {q.playing && q.last && (
        <>
          <div className="bs-panel bs-question">
            <p className="bs-label">{`Question ${q.answered.length}`}</p>
            <h2>{q.last.prompt}</h2>
          </div>
          <div className="bs-answers">
            {q.last.choices.map((choice, i) => {
              const right = i === q.last!.answer
              const picked = i === q.last!.choice
              const cls = right
                ? `bs-answer bs-right${motion && q.last!.correct ? ' bs-pop' : ''}`
                : picked
                  ? `bs-answer bs-wrong${motion ? ' bs-shake' : ''}`
                  : 'bs-answer bs-answer--dim'
              return (
                <button key={i} type="button" className={cls} disabled>
                  <span className="bs-answer__badge" aria-hidden="true">{BADGES[i]}</span>
                  <span>{choice}</span>
                </button>
              )
            })}
          </div>
          <p className="bs-verdict" role="status">{q.last.correct ? 'Right!' : q.last.timedOut ? "Time's up" : 'Not quite'}</p>
          <p className="bs-fact">{q.last.fact}</p>
          <button type="button" className="bs-b3" disabled={q.busy} onClick={q.next}>Next</button>
        </>
      )}

      {/* Once over, the player's own answers (the last one never had a result view); after the reveal the explanation lists them. */}
      {!q.playing && q.answered.length > 0 && !puzzle.attempt.explanation && (
        <ol className="plain-list bs-review" aria-label="Your answers">
          {q.answered.map((a, i) => (
            <li key={i} className="bs-panel">
              <p className="strong">
                <span aria-hidden="true">{a.correct ? '✓ ' : '✗ '}</span>
                {a.prompt}
              </p>
              <p>{`Answer: ${a.choices[a.answer]}`}</p>
              <p className="soft">{a.fact}</p>
            </li>
          ))}
        </ol>
      )}

      {q.playing && <span role="status" data-testid="quiz-time-status" className="visually-hidden">{q.current ? announcement(q.secondsLeft) : ''}</span>}
    </PuzzleChrome>
  )
}
