import { useState } from 'react'
import type { ReactNode } from 'react'
import type { GameError } from '../api/play'
import type { Explanation, PuzzleView } from '../api/types'
import { GameFrame } from '../arcade/GameFrame'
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
  children?: ReactNode
}

/**
 * What every puzzle screen shares, inside the arcade frame (Back, lives, points pot, the game's badge): the
 * practice banner, the finished result with its explanation, the puzzle itself (children), the hint text, the
 * Hint power-up and Give up while playing, and an error banner.
 */
export function PuzzleChrome({ kind, puzzle, date, busy, error, onHint, onGiveUp, onRetry, lives, children }: PuzzleChromeProps) {
  const [confirming, setConfirming] = useState(false)
  const { attempt } = puzzle
  const playing = attempt.status === 'playing'
  return (
    <div className="puzzle">
      <GameFrame kind={kind} puzzle={puzzle} lives={lives === undefined ? livesFor(puzzle) : lives} pot={potFor(puzzle)}>
        {attempt.practice && <p className="practice-banner">Practice — scores nothing</p>}
        {error && <ErrorBanner error={error} onRetry={onRetry} />}
        {!playing && <ResultPanel puzzle={puzzle} date={date} />}
        {children}
        {playing && (
          <>
            {attempt.hint?.type === 'text' && <p>{`Hint: ${attempt.hint.text}`}</p>}
            <div className="bs-actions">
              {!attempt.hintUsed && (
                <PowerUp label="Hint" cost="−30%" description="Takes 30% off this game's points." disabled={busy} onClick={onHint} />
              )}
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

function ResultPanel({ puzzle, date }: { puzzle: PuzzleView; date: string }) {
  const { attempt } = puzzle
  const title = attempt.status === 'solved' ? 'Solved' : attempt.status === 'failed' ? 'Not solved' : 'You gave up'
  const local = new Intl.DateTimeFormat(undefined, { dateStyle: 'short', timeStyle: 'short' }).format(revealAt(date))
  return (
    <section className="card result">
      <div aria-live="polite">
        <h2>{title}</h2>
        <p>{`${attempt.score} pts`}</p>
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
