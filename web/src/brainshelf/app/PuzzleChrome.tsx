import { useState } from 'react'
import type { ReactNode } from 'react'
import type { GameError } from '../api/play'
import type { Explanation, PuzzleView } from '../api/types'
import { revealAt } from '../core/days'
import { ConfirmDialog } from '../ui/ConfirmDialog'
import type { Kind } from '../core/kinds'
import { ErrorBanner } from './ErrorBanner'
import { KIND_STYLE } from './kindStyle'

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
  children?: ReactNode
}

/**
 * What every puzzle screen shares: the practice banner, the kind title, the finished result with its
 * explanation, the puzzle itself (children), the hint text, Hint and Give up while playing, and an error banner.
 */
export function PuzzleChrome({ kind, puzzle, date, busy, error, onHint, onGiveUp, onRetry, children }: PuzzleChromeProps) {
  const [confirming, setConfirming] = useState(false)
  const { attempt } = puzzle
  const playing = attempt.status === 'playing'
  return (
    <div className="puzzle">
      {attempt.practice && <p className="practice-banner">Practice — scores nothing</p>}
      <h1 className="puzzle-title" style={{ color: KIND_STYLE[kind].accent }}>
        {KIND_STYLE[kind].title}
      </h1>
      {error && <ErrorBanner error={error} onRetry={onRetry} />}
      {!playing && <ResultPanel puzzle={puzzle} date={date} />}
      {children}
      {playing && (
        <>
          {attempt.hint?.type === 'text' && <p>{`Hint: ${attempt.hint.text}`}</p>}
          <div className="row">
            {!attempt.hintUsed && (
              <button type="button" className="btn btn-outline" disabled={busy} onClick={onHint}>
                Hint
              </button>
            )}
            <button type="button" className="btn btn-outline" disabled={busy} onClick={() => setConfirming(true)}>
              Give up
            </button>
          </div>
        </>
      )}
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
  }
}
