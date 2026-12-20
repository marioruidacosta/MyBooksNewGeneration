import { useMemo } from 'react'
import { Link, Navigate, useNavigate, useParams } from '@tanstack/react-router'
import { ErrorBanner } from '../../app/ErrorBanner'
import { ArcadeContext } from '../../arcade/arcadeContext'
import type { ArcadeState } from '../../arcade/arcadeContext'
import { BackLinkContext } from '../../arcade/backLink'
import { dayMax, nextToPlay } from '../../core/progress'
import { KINDS } from '../../core/kinds'
import type { Kind } from '../../core/kinds'
import { BridgeScreen } from '../bridge/BridgeScreen'
import { FirstLineScreen } from '../firstline/FirstLineScreen'
import { GlyphScreen } from '../glyph/GlyphScreen'
import { QuizScreen } from '../quiz/QuizScreen'
import { RuleScreen } from '../rule/RuleScreen'
import { ShelfScreen } from '../shelf/ShelfScreen'
import { usePuzzle } from './usePuzzle'

/** `/brainshelf/play/$date/$kind`: loads the puzzle, then hands it to the screen of its kind. */
export function PuzzleRoute() {
  const { date = '', kind = '' } = useParams({ strict: false })
  if (!KINDS.includes(kind as Kind)) return <Navigate to="/brainshelf" replace />
  return <LoadedPuzzle key={`${date}/${kind}`} date={date} kind={kind as Kind} />
}

function LoadedPuzzle({ date, kind }: { date: string; kind: Kind }) {
  const { puzzle, day, feedback, error, loading, reload, apply } = usePuzzle(date, kind)
  const navigate = useNavigate()
  const props = { date, apply, reload }
  const practice = puzzle?.attempt.practice ?? false
  const arcade = useMemo<ArcadeState>(() => ({
    feedback,
    finish: day && {
      todayScore: day.puzzles.reduce((sum, p) => sum + p.attempt.score, 0),
      dayMax: dayMax(day),
      label: practice ? 'Practice' : 'Today',
      next: nextToPlay(day),
      onNext: (next) => void navigate({ to: '/brainshelf/play/$date/$kind', params: { date, kind: next } }),
      onBoard: () => void (practice ? navigate({ to: '/brainshelf/practice/$date', params: { date } }) : navigate({ to: '/brainshelf' })),
    },
  }), [feedback, day, practice, date, navigate])
  const back = practice
    ? <Link to="/brainshelf/practice/$date" params={{ date }} className="back-link">Back</Link>
    : <Link to="/brainshelf" className="back-link">Back</Link>
  return (
    <main className="screen">
      {/* Once the puzzle is here, Back sits in the game frame's top row. */}
      {!puzzle && <header className="back-header">{back}</header>}
      <BackLinkContext.Provider value={back}>
      <ArcadeContext.Provider value={arcade}>
      {error && !puzzle && <ErrorBanner error={error} onRetry={reload} />}
      {loading && !puzzle && !error && <p role="status" className="center soft">Loading…</p>}
      {puzzle?.kind === 'secret_rule' && <RuleScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'glyph' && <GlyphScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'bridge' && <BridgeScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'first_line' && <FirstLineScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'shelf_order' && <ShelfScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'books_quiz' && <QuizScreen {...props} puzzle={puzzle} />}
      </ArcadeContext.Provider>
      </BackLinkContext.Provider>
    </main>
  )
}
