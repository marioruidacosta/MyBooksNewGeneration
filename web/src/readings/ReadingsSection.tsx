import { useId, useRef, useState } from 'react'
import { progressOf } from '../book/progress'
import { dayText, parseDay } from '../book/parse'
import { Icon } from '../clubs/ClubUi'
import { HALF_DATE } from '../clubs/text'
import { Dialog } from '../community/ui'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { formatDay } from '../text/dates'
import { useToast } from '../ui/toastContext'
import { addReading, changeReading, stopReadingAgain } from './keep'
import { monthsRead, readingDays, readingForThe, readingProblem, readTimes, type Reading } from './readings'

/** The readings the book page lists: for a Read book its own, the latest, and then the [earlier] ones. */
const listed = (book: Book, earlier: Reading[]): Reading[] =>
  book.status === 'READ' ? [{ started: book.dateStarted, finished: book.dateRead }, ...earlier] : earlier

/** Under the author, for a book with [earlier] readings: how often it was read and when, or which time this is and how far. */
export function HowOften({ book, earlier }: { book: Book; earlier: Reading[] }) {
  if (earlier.length === 0) return null
  const all = listed(book, earlier)
  if (book.status !== 'READING') {
    const months = monthsRead(all)
    return (
      <div className="how-often">
        <p className="how-often__times">{readTimes(all.length)}</p>
        {months !== null && <p>{months}</p>}
      </div>
    )
  }
  const percent = progressOf(book) ?? 0
  const pages = book.pageCount !== null && book.pageCount > 0 ? ` of ${String(book.pageCount)}` : ''
  return (
    <div className="how-often">
      <p className="how-often__times">{readingForThe(earlier.length + 1)}</p>
      <span className="shelf-progress" role="progressbar" aria-label={`${book.title} progress`} aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent}>
        <span style={{ width: `${String(percent)}%` }} />
      </span>
      <p>{book.currentPage !== null ? `Page ${String(book.currentPage)}${pages}` : `${String(percent)}%`}</p>
    </div>
  )
}

const finishedText = (r: Reading) => (r.finished === null ? 'Finish date not known' : `Finished ${formatDay(r.finished)}`)

function startedText(r: Reading): string {
  const started = r.started === null ? 'Start date not known' : `Started ${formatDay(r.started)}`
  const days = readingDays(r)
  return days === null ? started : `${started}, ${String(days)} ${days === 1 ? 'day' : 'days'}`
}

function Row({ title, text, action, name, onClick }: { title: string; text?: string; action: string; name: string; onClick: () => void }) {
  return (
    <li>
      <span className="readings__text">
        <strong>{title}</strong>
        {text !== undefined && <span className="club-soft">{text}</span>}
      </span>
      <button type="button" className="club-link" aria-label={name} onClick={onClick}>{action}</button>
    </li>
  )
}

/** "Add an earlier reading", with the sheet it opens. */
export function AddReading({ store, id }: { store: LibraryStore; id: string }) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <button type="button" className="club-invite readings__add" onClick={() => setOpen(true)}>
        <span aria-hidden="true"><Icon name="plus" /></span>Add an earlier reading
      </button>
      {open && <ReadingDays reading={null} onSave={(next) => addReading(store, id, next)} onClose={() => setOpen(false)} />}
    </>
  )
}

/**
 * Every time the book was read, each to change; while it is read again, that one first, to stop. A Read book can be read
 * again from here. Nothing for a book that wasn't read yet.
 */
export function Readings({ store, book, earlier, onReadAgain }: { store: LibraryStore; book: Book; earlier: Reading[]; onReadAgain: () => void }) {
  const toast = useToast()
  const titleId = useId()
  const [changing, setChanging] = useState<Reading | null>(null)
  if (book.status !== 'READ' && earlier.length === 0) return null
  const again = book.status === 'READING'
  const remove = (gone: Reading) => {
    changeReading(store, book.id, gone, null)
    setChanging(null)
    toast.show('Reading deleted', { label: 'Undo', run: () => addReading(store, book.id, gone) })
  }
  return (
    <div className="readings">
      {book.status === 'READ' && <button type="button" className="primary readings__again" onClick={onReadAgain}>Read again</button>}
      <section className="book-section" aria-labelledby={titleId}>
        <h2 id={titleId}>Readings</h2>
        <ul className="readings__list">
          {again && (
            <Row
              title="Now" text={book.dateStarted === null ? 'Start date not known' : `Started ${formatDay(book.dateStarted)}`}
              action="Stop" name="Stop reading it again" onClick={() => stopReadingAgain(store, book.id)}
            />
          )}
          {listed(book, earlier).map((r, i) => (
            <Row
              key={i} title={finishedText(r)} text={again ? undefined : startedText(r)}
              action="Change" name={`Change: ${finishedText(r)}`} onClick={() => setChanging(r)}
            />
          ))}
        </ul>
      </section>
      {again && <p className="club-soft">Stop puts the book back in Read, with its earlier readings as they were.</p>}
      <AddReading store={store} id={book.id} />
      {changing && (
        <ReadingDays
          reading={changing} onSave={(next) => changeReading(store, book.id, changing, next)}
          onDelete={earlier.length > 0 ? () => remove(changing) : undefined} onClose={() => setChanging(null)}
        />
      )}
    </div>
  )
}

/** Changes the days of a reading, or adds one; a reading whose last day isn't known counts as one too. */
function ReadingDays({ reading, onSave, onDelete, onClose }: {
  reading: Reading | null
  onSave: (next: Reading) => void
  onDelete?: () => void
  onClose: () => void
}) {
  const id = useId()
  const [started, setStarted] = useState(dayText(reading?.started ?? null))
  const [finished, setFinished] = useState(dayText(reading?.finished ?? null))
  const [error, setError] = useState<string | null>(null)
  const fields = [useRef<HTMLInputElement>(null), useRef<HTMLInputElement>(null)]
  // A day left as it was keeps its hour too.
  const moment = (day: string, was: number | null | undefined) =>
    day === '' ? null : was != null && dayText(was) === day ? was : (parseDay(day) ?? null)
  const next: Reading = { started: moment(started, reading?.started), finished: moment(finished, reading?.finished) }
  const problem = readingProblem(next) ?? error
  // A year still being typed is no year yet.
  const whole = [started, finished].every((d) => d === '' || (d >= '1900-01-01' && d <= '2100-12-31'))
  const save = () => {
    // A browser gives "" also for a date with an empty day, month or year; that is not the same as no date.
    if (fields.some((f) => f.current?.validity.badInput)) return setError(HALF_DATE)
    onSave(next)
    onClose()
  }
  return (
    <Dialog title={reading === null ? 'Add an earlier reading' : 'Change this reading'} onClose={onClose} sheet>
      <div className="club-finish">
        <label htmlFor={`${id}-s`}>Started</label>
        <div className="club-date">
          <Icon name="calendar" />
          <input ref={fields[0]} id={`${id}-s`} type="date" value={started} onChange={(e) => { setStarted(e.target.value); setError(null) }} />
          {started !== '' && <button type="button" className="club-link" onClick={() => setStarted('')}>Remove date</button>}
        </div>
        <label htmlFor={`${id}-f`}>Finished</label>
        <div className="club-date">
          <Icon name="calendar" />
          <input ref={fields[1]} id={`${id}-f`} type="date" value={finished} onChange={(e) => { setFinished(e.target.value); setError(null) }} />
        </div>
      </div>
      {finished === '' && <p className="club-soft readings__hint">Without this day it counts as a time read, but toward no year&apos;s challenge.</p>}
      {problem !== null && <p className="error" role="alert">{problem}</p>}
      {onDelete && <button type="button" className="club-link readings__delete" onClick={onDelete}>Delete this reading</button>}
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={readingProblem(next) !== null || !whole} onClick={save}>Save</button>
      </div>
    </Dialog>
  )
}
