import type { CSSProperties } from 'react'
import { Link } from '@tanstack/react-router'
import type { PuzzleView } from '../../api/types'
import { KindIcon } from '../../app/kinds'
import { KIND_STYLE } from '../../app/kindStyle'
import { Stars } from '../../arcade/Stars'
import type { Kind } from '../../core/kinds'
import { nextToPlay } from '../../core/progress'
import { inKindOrder, puzzleChip } from './chips'

const kindVars = (kind: Kind) => ({ '--c': KIND_STYLE[kind].accent, '--g1': KIND_STYLE[kind].deep }) as CSSProperties

/** The tile's one-line status: the result, Continue on a started game, Play next, else the difficulty. */
function statusLine(puzzle: PuzzleView, next: boolean): string {
  const chip = puzzleChip(puzzle)
  if (puzzle.attempt.status !== 'playing') return `${chip.label} · ${puzzle.attempt.score} pts`
  if (chip.label !== 'Play') return chip.label
  return next ? 'Play next' : `Difficulty ${puzzle.difficulty}/7`
}

export function PuzzleTile({ puzzle, date, next, motion }: { puzzle: PuzzleView; date: string; next: boolean; motion: boolean }) {
  const style = KIND_STYLE[puzzle.kind]
  const done = puzzle.attempt.status !== 'playing'
  const cls = ['bs-tile', next ? 'bs-tile--next' : '', next && motion ? 'bs-pulse' : ''].filter(Boolean).join(' ')
  return (
    <Link to="/brainshelf/play/$date/$kind" params={{ date, kind: puzzle.kind }} className={cls} style={kindVars(puzzle.kind)}>
      <span className="bs-tile__top">
        <span className="bs-tile__icon" aria-hidden="true"><KindIcon kind={puzzle.kind} size={24} /></span>
        {done && <Stars score={puzzle.attempt.score} motion={false} />}
      </span>
      <span className="bs-tile__body">
        <h2 className="bs-tile__title">{style.title}</h2>
        <span className="bs-tile__status">{statusLine(puzzle, next)}</span>
      </span>
    </Link>
  )
}

/** The day's points bar with its caption, e.g. "Today 180 / 600 · 2 of 6 done". */
export function PointsBar({ share, caption, motion }: { share: number; caption: string; motion: boolean }) {
  return (
    <div className="bs-xp">
      <div className="bs-bar" aria-hidden="true">
        <div className={motion ? 'bs-bar__fill bs-shine' : 'bs-bar__fill'} style={{ width: `${Math.min(100, Math.max(0, share))}%` }} />
      </div>
      <p className="bs-xp__caption">{caption}</p>
    </div>
  )
}

/** The tiles in kind order (six, or fewer on an older day) and Continue to the next game still being played. */
export function DayBoard({ date, puzzles, motion }: { date: string; puzzles: PuzzleView[]; motion: boolean }) {
  const ordered = inKindOrder(puzzles)
  const next = nextToPlay({ date, puzzles })
  return (
    <>
      <div className="bs-grid">
        {ordered.map((p) => (
          <PuzzleTile key={p.kind} puzzle={p} date={date} next={p.kind === next} motion={motion} />
        ))}
      </div>
      {next && (
        <Link to="/brainshelf/play/$date/$kind" params={{ date, kind: next }} className="bs-b3 bs-b3--gold bs-continue">
          {`Continue: ${KIND_STYLE[next].title}`}
        </Link>
      )}
    </>
  )
}

/** A past day's six games as small icon tiles. */
export function MiniTiles({ date, kinds }: { date: string; kinds: Kind[] }) {
  return (
    <div className="bs-minis">
      {kinds.map((kind) => (
        <Link key={kind} to="/brainshelf/play/$date/$kind" params={{ date, kind }} className="bs-mini" aria-label={KIND_STYLE[kind].title} style={kindVars(kind)}>
          <KindIcon kind={kind} size={22} />
        </Link>
      ))}
    </div>
  )
}
