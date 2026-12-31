import { useId, useRef, useState } from 'react'
import { Icon } from '../clubs/ClubUi'
import { HALF_DATE } from '../clubs/text'
import { Dialog } from '../community/ui'
import type { Book } from '../sync/model'
import { formatDay } from '../text/dates'
import { dayText, parseDay } from './parse'
import { parseProgress, progressChange, progressOf } from './progress'

/** "Page 120 of 535 · 22%", "Page 120" or "22%", as the app's progressText; for a book put aside, where it was left. */
function progressText(book: Book): string {
  const { currentPage: page, pageCount: count, progressPercent: percent } = book
  const stopped = book.status === 'DID_NOT_FINISH'
  if (page !== null) {
    const at = count !== null && percent !== null ? `${String(page)} of ${String(count)} · ${String(percent)}%` : String(page)
    return stopped ? `Stopped on page ${at}` : `Page ${at}`
  }
  if (percent !== null) return stopped ? `Stopped at ${String(percent)}%` : `${String(percent)}%`
  return 'No progress yet'
}

type Props = {
  book: Book
  /** Saves these fields of the book. */
  onSave: (fields: Record<string, unknown>) => void
  onMarkRead: () => void
}

/**
 * A book begun: the day it was started, how far it was read, and a box for the page or percentage reached, as the app's
 * ReadingSection. Update (or Enter) saves what is in the box.
 */
export function ReadingNow({ book, onSave, onMarkRead }: Props) {
  const [byPages, setByPages] = useState(book.currentPage !== null || book.progressPercent === null)
  const [text, setText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [pickingDay, setPickingDay] = useState(false)
  const errorId = useId()
  const progress = progressOf(book)
  const what = byPages ? 'Page' : '%'
  const choose = (pages: boolean) => {
    setByPages(pages)
    setError(null)
  }
  const update = () => {
    const n = parseProgress(text, byPages)
    if (n === null) return setError(byPages ? 'Enter a page number' : 'Enter a percentage')
    setText('')
    onSave(progressChange(book, byPages ? { page: n } : { percent: n }))
  }
  return (
    <>
      <div className="reading-row">
        <p className="reading-started">{book.dateStarted !== null ? `Started on ${formatDay(book.dateStarted)}` : 'Start date not set'}</p>
        <button type="button" className="club-link" aria-label="Change the start date" onClick={() => setPickingDay(true)}>Change</button>
      </div>
      <div className="reading-row">
        <p className="reading-progress">{progressText(book)}</p>
        {/* A look can stamp the day it was started, as a library card is (Card Catalogue); the row above says it. */}
        {book.dateStarted !== null && <span className="stamp" aria-hidden="true"><span>Started</span><br /><span>{formatDay(book.dateStarted)}</span></span>}
      </div>
      {progress !== null && (
        <span
          className="shelf-progress reading-bar" role="progressbar" aria-label={`${book.title} progress`}
          aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress}
        >
          <span style={{ width: `${String(progress)}%` }} />
        </span>
      )}
      <form
        className="reading-update" noValidate
        onSubmit={(e) => {
          e.preventDefault()
          update()
        }}
      >
        <div className="medium-choice" role="radiogroup" aria-label="Progress in">
          <label><input type="radio" name="progress-in" checked={byPages} onChange={() => choose(true)} /> Pages</label>
          <label><input type="radio" name="progress-in" checked={!byPages} onChange={() => choose(false)} /> %</label>
        </div>
        <div className="reading-update__row">
          <input
            type="text" inputMode="numeric" autoComplete="off" aria-label={what} placeholder={what} value={text}
            aria-invalid={error !== null || undefined} aria-describedby={error === null ? undefined : errorId}
            onChange={(e) => {
              setText(e.target.value)
              setError(null)
            }}
          />
          {/* Not a submit button, which every look fills: Mark as read is the one to stand out. Enter still submits. */}
          <button type="button" disabled={text === ''} onClick={update}>Update</button>
          <button type="button" className="primary" onClick={onMarkRead}>Mark as read</button>
        </div>
        {error !== null && <p id={errorId} className="error" role="alert">{error}</p>}
      </form>
      {pickingDay && <StartDate started={book.dateStarted} onSave={(day) => onSave({ date_started: day })} onClose={() => setPickingDay(false)} />}
    </>
  )
}

/** Chooses the day a book was started. */
function StartDate({ started, onSave, onClose }: { started: number | null; onSave: (day: number) => void; onClose: () => void }) {
  const id = useId()
  const was = dayText(started)
  const [day, setDay] = useState(was === '' ? dayText(Date.now()) : was)
  const [error, setError] = useState<string | null>(null)
  const box = useRef<HTMLInputElement>(null)
  // A year still being typed is no year yet.
  const whole = day >= '1900-01-01' && day <= '2100-12-31'
  const save = () => {
    if (box.current?.validity.badInput) return setError(HALF_DATE)
    const next = parseDay(day)
    // A day left as it was keeps its hour too.
    if (next != null && day !== was) onSave(next)
    onClose()
  }
  return (
    <Dialog title="Start date" onClose={onClose} sheet>
      <div className="club-finish">
        <label htmlFor={id}>Started</label>
        <div className="club-date">
          <Icon name="calendar" />
          <input ref={box} id={id} type="date" value={day} onChange={(e) => { setDay(e.target.value); setError(null) }} />
        </div>
      </div>
      {error !== null && <p className="error" role="alert">{error}</p>}
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={!whole} onClick={save}>Save</button>
      </div>
    </Dialog>
  )
}
