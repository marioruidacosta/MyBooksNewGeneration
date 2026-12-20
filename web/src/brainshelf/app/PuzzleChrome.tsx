import { useContext, useState } from 'react'
import type { ReactNode } from 'react'
import type { GameError } from '../api/play'
import type { AttemptView, Explanation, PuzzleView } from '../api/types'
import { ArcadeContext } from '../arcade/arcadeContext'
import { FinishScreen } from '../arcade/FinishScreen'
import { GameFrame } from '../arcade/GameFrame'
import { useMotion } from '../arcade/motion'
import { PowerUp } from '../arcade/PowerUp'
import { revealAt } from '../core/days'
import { livesFor, potFor, type Lives } from '../core/pot'
import { ConfirmDialog } from '../ui/ConfirmDialog'
import type { Kind } from '../core/kinds'
import { ErrorBanner } from './ErrorBanner'

interface PuzzleChromeProps {
  kind: Kind
  puzzle: PuzzleView
  /** The puzzle's day, for "The answer appears at ...". */
  date: string
  busy: boolean
  error: GameError | null
  onHint: () => void
  onGiveUp: () => void
  onRetry: () => void
  /** Lives to show instead of livesFor(puzzle), e.g. Bridge's links left. */
  lives?: Lives | null
  /** Replaces the Hint power-up (the quiz's 50:50); null shows none. */
  power?: ReactNode
  /** Replaces the points pot in the top row (the quiz timer). */
  topRight?: ReactNode
  children?: ReactNode
}

/** The finish screen's line on how it went. */
function detailFor(attempt: AttemptView): string {
  if (attempt.quiz) return `${attempt.quiz.answered.filter((q) => q.correct).length} of ${attempt.quiz.answered.length} right`
  if (attempt.status === 'failed') return 'Out of tries'
  if (attempt.status === 'gave_up') return 'You gave up'
  return attempt.hintUsed ? 'Hint used' : 'No hint'
}

/**
 * What every puzzle screen shares, inside the arcade frame (Back, lives, points pot, the game's badge): the
 * practice banner, the finish screen and the result with its explanation once over, the puzzle itself (children,
 * which pop on a right verdict and shake on a wrong one), the hint text, the Hint power-up and Give up while
 * playing, and an error banner.
 */
export function PuzzleChrome({ kind, puzzle, date, busy, error, onHint, onGiveUp, onRetry, lives, power, topRight, children }: PuzzleChromeProps) {
  const [confirming, setConfirming] = useState(false)
  const { finish, feedback } = useContext(ArcadeContext)
  const motion = useMotion()
  const { attempt } = puzzle
  const playing = attempt.status === 'playing'
  // Two class sets per tone, so a second verdict of the same tone restarts the animation.
  const verdictClass = motion && feedback ? ` ${feedback.tone === 'right' ? 'bs-pop' : 'bs-shake'}${feedback.n % 2 ? ' bs-again' : ''}` : ''
  return (
    <div className="puzzle">
      <GameFrame kind={kind} puzzle={puzzle} lives={lives === undefined ? livesFor(puzzle) : lives} pot={potFor(puzzle)} topRight={topRight}>
        {attempt.practice && <p className="practice-banner">Practice — scores nothing</p>}
        {error && <ErrorBanner error={error} onRetry={onRetry} />}
        {!playing && finish && (
          <FinishScreen
            kind={kind}
            score={attempt.score}
            detail={detailFor(attempt)}
            todayScore={finish.todayScore}
            label={finish.label}
            dayMax={finish.dayMax}
            next={finish.next ? { kind: finish.next, onPlay: () => finish.onNext(finish.next!) } : undefined}
            onBoard={finish.onBoard}
            // Confetti and popping stars only for a game that ended in this visit, not one opened again later.
            reducedMotion={!motion || !feedback}
          />
        )}
        {!playing && <ResultPanel puzzle={puzzle} date={date} showScore={!finish} />}
        <div className={`bs-play${verdictClass}`}>{children}</div>
        {playing && (
          <>
            {attempt.hint?.type === 'text' && <p>{`Hint: ${attempt.hint.text}`}</p>}
            <div className="bs-actions">
              {power !== undefined
                ? power
                : !attempt.hintUsed && <PowerUp label="Hint" cost="−30%" description="Takes 30% off this game's points." disabled={busy} onClick={onHint} />}
              <button type="button" className="bs-b3 bs-b3--ghost" disabled={busy} onClick={() => setConfirming(true)}>
                Give up
              </button>
            </div>
          </>
        )}
      </GameFrame>
      {confirming && playing && (
        <ConfirmDialog
          title="Give up this puzzle?"
          body={attempt.practice ? 'This practice puzzle ends and shows the answer now.' : 'You will score nothing for it today.'}
          confirmLabel="Give up"
          busy={busy}
          onCancel={() => setConfirming(false)}
          onConfirm={() => {
            setConfirming(false)
            onGiveUp()
          }}
        />
      )}
    </div>
  )
}

function ResultPanel({ puzzle, date, showScore }: { puzzle: PuzzleView; date: string; showScore: boolean }) {
  const { attempt } = puzzle
  const title = attempt.status === 'solved' ? 'Solved' : attempt.status === 'failed' ? 'Not solved' : 'You gave up'
  const local = new Intl.DateTimeFormat(undefined, { dateStyle: 'short', timeStyle: 'short' }).format(revealAt(date))
  return (
    <section className="card result">
      <div aria-live="polite">
        <h2>{title}</h2>
        {showScore && <p>{`${attempt.score} pts`}</p>}
      </div>
      {attempt.explanation ? (
        <ExplanationText explanation={attempt.explanation} />
      ) : (
        attempt.status !== 'solved' && <p>{`The answer appears at ${local}.`}</p>
      )}
    </section>
  )
}

function ExplanationText({ explanation }: { explanation: Explanation }) {
  switch (explanation.kind) {
    case 'secret_rule':
      return <p>{`The rule was: ${explanation.rule}`}</p>
    case 'glyph':
      return (
        <>
          <p>{`The answer: ${explanation.answer.join(' ')}`}</p>
          <p>{explanation.order}</p>
        </>
      )
    case 'bridge':
      return <p>{`One way across: ${explanation.examplePath.join(' → ')}`}</p>
    case 'first_line':
      return (
        <>
          <p className="strong">{`${explanation.title} by ${explanation.author} (${explanation.year})`}</p>
          <p className="quote">{explanation.text}</p>
        </>
      )
    case 'shelf_order':
      return (
        <div>
          <p className="strong">Publication order</p>
          <ol className="plain-list">
            {explanation.books.map((book, i) => (
              <li key={book.id}>{`${i + 1}. ${book.title} by ${book.author} (${book.year})`}</li>
            ))}
          </ol>
        </div>
      )
    case 'books_quiz':
      return (
        <ol className="plain-list">
          {explanation.questions.map((q) => (
            <li key={q.prompt}>
              <p className="strong">{q.prompt}</p>
              <p>{q.choices[q.answer]}</p>
              <p className="soft">{q.fact}</p>
            </li>
          ))}
        </ol>
      )
  }
}
