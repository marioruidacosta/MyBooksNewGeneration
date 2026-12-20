import { Link } from '@tanstack/react-router'
import type { PuzzleView } from '../../api/types'
import { KindIcon } from '../../app/kinds'
import { KIND_STYLE } from '../../app/kindStyle'
import { inKindOrder, puzzleChip } from './chips'

export function ProgressRing({ done, total }: { done: number; total: number }) {
  const r = 38
  const circumference = 2 * Math.PI * r
  return (
    <div className="ring" role="img" aria-label={`${done} of ${total} puzzles finished`}>
      <svg viewBox="0 0 88 88" width="88" height="88" aria-hidden="true" focusable="false">
        <circle cx="44" cy="44" r={r} fill="none" stroke="var(--ink-soft)" strokeOpacity="0.2" strokeWidth="10" />
        {done > 0 && total > 0 && (
          <circle
            cx="44" cy="44" r={r} fill="none" stroke="var(--rule-accent)" strokeWidth="10" strokeLinecap="round"
            strokeDasharray={`${(circumference * done) / total} ${circumference}`}
            transform="rotate(-90 44 44)"
          />
        )}
      </svg>
      <span className="ring-text" aria-hidden="true">{`${done}/${total}`}</span>
    </div>
  )
}

export function PuzzleCard({ puzzle, date }: { puzzle: PuzzleView; date: string }) {
  const style = KIND_STYLE[puzzle.kind]
  const chip = puzzleChip(puzzle)
  return (
    <Link
      to="/brainshelf/play/$date/$kind"
      params={{ date, kind: puzzle.kind }}
      className="puzzle-card"
      style={{ background: style.container, borderLeftColor: style.accent }}
    >
      <KindIcon kind={puzzle.kind} />
      <div className="puzzle-card-body">
        <h2 style={{ color: style.accent }}>{style.title}</h2>
        <p className="soft">{style.hint}</p>
        {puzzle.attempt.status !== 'playing' && <p className="strong">{`${chip.label} · ${puzzle.attempt.score} pts`}</p>}
        <p className="soft small">{`Difficulty ${puzzle.difficulty}/7`}</p>
      </div>
      <span className={chip.playable ? 'chip chip-playable' : 'chip'} style={{ borderColor: style.accent }}>
        {chip.label}
      </span>
    </Link>
  )
}

/** Ring plus the five (or fewer, for an old day) cards. */
export function DayCards({ date, puzzles }: { date: string; puzzles: PuzzleView[] }) {
  const ordered = inKindOrder(puzzles)
  return (
    <>
      {ordered.map((p) => (
        <PuzzleCard key={p.kind} puzzle={p} date={date} />
      ))}
    </>
  )
}
