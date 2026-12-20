import { Link, Navigate, useParams } from '@tanstack/react-router'
import { ErrorBanner } from '../../app/ErrorBanner'
import { BackLinkContext } from '../../arcade/backLink'
import { KINDS } from '../../core/kinds'
import type { Kind } from '../../core/kinds'
import { BridgeScreen } from '../bridge/BridgeScreen'
import { FirstLineScreen } from '../firstline/FirstLineScreen'
import { GlyphScreen } from '../glyph/GlyphScreen'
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
  const { puzzle, error, loading, reload, apply } = usePuzzle(date, kind)
  const props = { date, apply, reload }
  const back = puzzle?.attempt.practice
    ? <Link to="/brainshelf/practice/$date" params={{ date }} className="back-link">Back</Link>
    : <Link to="/brainshelf" className="back-link">Back</Link>
  return (
    <main className="screen">
      {/* Once the puzzle is here, Back sits in the game frame's top row. */}
      {!puzzle && <header className="back-header">{back}</header>}
      <BackLinkContext.Provider value={back}>
      {error && !puzzle && <ErrorBanner error={error} onRetry={reload} />}
      {loading && !puzzle && !error && <p role="status" className="center soft">Loading…</p>}
      {puzzle?.kind === 'secret_rule' && <RuleScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'glyph' && <GlyphScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'bridge' && <BridgeScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'first_line' && <FirstLineScreen {...props} puzzle={puzzle} />}
      {puzzle?.kind === 'shelf_order' && <ShelfScreen {...props} puzzle={puzzle} />}
      </BackLinkContext.Provider>
    </main>
  )
}
