import { Link, useParams } from '@tanstack/react-router'
import { ErrorBanner } from '../../app/ErrorBanner'
import { KindIcon } from '../../app/kinds'
import { KIND_STYLE } from '../../app/kindStyle'
import { useBrainshelf } from '../../services'
import { pastDays, todayUtc, weekdayLabel } from '../../core/days'
import { KINDS } from '../../core/kinds'
import { DayCards, ProgressRing } from './DayCards'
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
        <section key={date} className="card">
          <h2>
            <Link to="/brainshelf/practice/$date" params={{ date }}>{`${weekdayLabel(date)}, ${date}`}</Link>
          </h2>
          <div className="row wrap">
            {KINDS.map((kind) => (
              <Link key={kind} to="/brainshelf/play/$date/$kind" params={{ date, kind }} className="chip chip-link">
                <KindIcon kind={kind} size={18} />
                {KIND_STYLE[kind].title}
              </Link>
            ))}
          </div>
        </section>
      ))}
    </main>
  )
}

/** One past day with its cards and progress. */
export function PracticeDayScreen() {
  const { date = '' } = useParams({ strict: false })
  const { day, error, loading, refresh } = useDay(date)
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
        <div className="today-hero">
          <ProgressRing done={done} total={puzzles.length} />
        </div>
      )}
      {day && <DayCards date={date} puzzles={puzzles} />}
    </main>
  )
}
