import { Link, useParams } from '@tanstack/react-router'
import { ErrorBanner } from '../../app/ErrorBanner'
import { useMotion } from '../../arcade/motion'
import { useBrainshelf } from '../../services'
import { pastDays, todayUtc, weekdayLabel } from '../../core/days'
import { KINDS } from '../../core/kinds'
import { DayBoard, MiniTiles, PointsBar } from './DayCards'
import { useDay } from './useDay'

/** Every past day since the first day, newest first; a past day's puzzles score nothing. */
export function PracticeScreen() {
  const { now } = useBrainshelf()
  const days = pastDays(todayUtc(now()))
  return (
    <main className="screen">
      <header className="back-header">
        <Link to="/brainshelf" className="back-link">Back</Link>
        <h1>Practice</h1>
      </header>
      <p className="soft">Replay any earlier day. Practice scores nothing.</p>
      {days.length === 0 && <p>No earlier days yet. Come back tomorrow.</p>}
      {days.map((date) => (
        <section key={date} className="bs-panel bs-practice-day">
          <h2>
            <Link to="/brainshelf/practice/$date" params={{ date }}>{`${weekdayLabel(date)}, ${date}`}</Link>
          </h2>
          <MiniTiles date={date} kinds={KINDS} />
        </section>
      ))}
    </main>
  )
}

/** One past day with its cards and progress. */
export function PracticeDayScreen() {
  const { date = '' } = useParams({ strict: false })
  const { day, error, loading, refresh } = useDay(date)
  const motion = useMotion()
  const puzzles = day?.puzzles ?? []
  const done = puzzles.filter((p) => p.attempt.status !== 'playing').length
  return (
    <main className="screen">
      <header className="back-header">
        <Link to="/brainshelf/practice" className="back-link">Back</Link>
        <h1>{`${weekdayLabel(date)}, `}<span className="no-break">{date}</span></h1>
      </header>
      {error && <ErrorBanner error={error} onRetry={refresh} />}
      {loading && !day && !error && <p role="status" className="center soft">Loading…</p>}
      {day && puzzles.length > 0 && (
        <PointsBar share={(100 * done) / puzzles.length} caption={`Practice · ${done} of ${puzzles.length} done`} motion={motion} />
      )}
      {day && <DayBoard date={date} puzzles={puzzles} motion={motion} />}
    </main>
  )
}
