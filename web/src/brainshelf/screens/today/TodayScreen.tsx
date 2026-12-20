import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { Countdown } from '../../app/Countdown'
import { ErrorBanner } from '../../app/ErrorBanner'
import { shortDate } from '../../app/format'
import { useBrainshelf } from '../../services'
import { DEFAULT_SHARE_LABELS, shareText } from '../../core/shareText'
import { dayMax } from '../../core/progress'
import { useMotion } from '../../arcade/motion'
import { DayBoard, PointsBar } from './DayCards'
import { useToday } from './useToday'

/** The arcade board: streak, date and points on top, the points bar, a tile per game and Continue. */
export function TodayScreen() {
  const { now } = useBrainshelf()
  const motion = useMotion()
  const today = useToday()
  const { date, puzzles } = today
  const done = puzzles.filter((p) => p.attempt.status !== 'playing').length
  const score = puzzles.reduce((sum, p) => sum + p.attempt.score, 0)
  const max = dayMax({ date: date ?? '', puzzles })
  const message = date ? shareText({ date, puzzles }, today.streak, DEFAULT_SHARE_LABELS) : null
  return (
    <main className="screen">
      <h1 className="visually-hidden">Brainshelf</h1>
      <div className="bs-hud">
        <span>
          {today.streak !== null && (
            <span className="bs-pill">
              <span aria-hidden="true" className={motion ? 'bs-flame' : undefined}>🔥</span>
              {`${today.streak}-day streak`}
            </span>
          )}
        </span>
        {date && <span className="bs-hud__date">{shortDate(date)}</span>}
        <span className="bs-pill">
          <span aria-hidden="true">{`⭐ ${score}`}</span>
          <span className="visually-hidden">{`${score} points today`}</span>
        </span>
      </div>
      {date && puzzles.length > 0 && (
        <PointsBar share={max > 0 ? (100 * score) / max : 0} caption={`Today ${score} / ${max} · ${done} of ${puzzles.length} done`} motion={motion} />
      )}
      {today.error && <ErrorBanner error={today.error} onRetry={today.refresh} />}
      {today.loading && puzzles.length === 0 && !today.error && <p role="status" className="center soft">Loading…</p>}
      {date && <DayBoard date={date} puzzles={puzzles} motion={motion} />}
      {date && puzzles.length > 0 && today.nextAt && (
        <div className="bs-panel center">
          <Countdown target={today.nextAt} now={now} />
        </div>
      )}
      {message && <ShareButton text={message} />}
      <Link to="/brainshelf/practice" className="bs-b3 bs-b3--ghost">
        Practice past days
      </Link>
    </main>
  )
}

/** Shown only once every puzzle of the day is finished. The share sheet where there is one, else the clipboard. */
function ShareButton({ text }: { text: string }) {
  const [note, setNote] = useState('')
  async function share() {
    try {
      if (typeof navigator.share === 'function') {
        await navigator.share({ text })
        return
      }
      await navigator.clipboard.writeText(text)
      setNote('Copied to the clipboard')
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return
      setNote('Could not share. Nothing was copied.')
    }
  }
  return (
    <>
      <button type="button" className="bs-b3 bs-b3--gold-plain" onClick={() => void share()}>
        Share result
      </button>
      {note && <p role="status" className="center soft">{note}</p>}
    </>
  )
}
