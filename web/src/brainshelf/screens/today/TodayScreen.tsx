import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { Countdown } from '../../app/Countdown'
import { ErrorBanner } from '../../app/ErrorBanner'
import { shortDate } from '../../app/format'
import { useBrainshelf } from '../../services'
import { DEFAULT_SHARE_LABELS, shareText } from '../../core/shareText'
import { DayCards, ProgressRing } from './DayCards'
import { useToday } from './useToday'

export function TodayScreen() {
  const { now } = useBrainshelf()
  const today = useToday()
  const { date, puzzles } = today
  const done = puzzles.filter((p) => p.attempt.status !== 'playing').length
  const score = puzzles.reduce((sum, p) => sum + p.attempt.score, 0)
  const message = date ? shareText({ date, puzzles }, today.streak, DEFAULT_SHARE_LABELS) : null
  return (
    <main className="screen">
      <header className="today-header">
        <h1>Brainshelf</h1>
        {date && <span className="soft">{shortDate(date)}</span>}
      </header>
      {date && puzzles.length > 0 && (
        <div className="today-hero">
          <ProgressRing done={done} total={puzzles.length} />
          {today.nextAt && <Countdown target={today.nextAt} now={now} />}
        </div>
      )}
      {today.error && <ErrorBanner error={today.error} onRetry={today.refresh} />}
      {today.loading && puzzles.length === 0 && !today.error && <p role="status" className="center soft">Loading…</p>}
      {date && <DayCards date={date} puzzles={puzzles} />}
      {date && puzzles.length > 0 && (
        <p className="today-footer">
          <span>{`Today ${score} pts`}</span>
          {today.streak !== null && <span>{`🔥 ${today.streak}-day streak`}</span>}
        </p>
      )}
      {message && <ShareButton text={message} />}
      <Link to="/brainshelf/practice" className="btn btn-outline btn-block">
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
      <button type="button" className="btn btn-block" onClick={() => void share()}>
        Share result
      </button>
      {note && <p role="status" className="center soft">{note}</p>}
    </>
  )
}
