import { useId, useRef, useState } from 'react'
import { dayText, parseDay } from '../book/parse'
import { Icon } from '../clubs/ClubUi'
import { HALF_DATE } from '../clubs/text'
import { Dialog } from '../community/ui'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { formatDay } from '../text/dates'
import { useToast } from '../ui/toastContext'
import { addReading, changeReading } from './keep'
import { readingProblem, type Reading } from './readings'

const dayOf = (at: number | null) => (at === null ? 'Not set' : formatDay(at))

/**
 * The times a book was read, each to change, and "Add an earlier reading": all a Read book's Reading section has, the
 * last of it for the others. Only the button for a book begun for the first time, nothing for one never begun.
 */
export function Readings({ store, book, earlier }: { store: LibraryStore; book: Book; earlier: Reading[] }) {
  const toast = useToast()
  const titleId = useId()
  /** The sheet: the reading to change, or 'add'. */
  const [open, setOpen] = useState<Reading | 'add' | null>(null)
  const read = book.status === 'READ'
  const begun = book.status === 'READING' || book.status === 'DID_NOT_FINISH'
  if (!read && !begun && earlier.length === 0) return null
  // A Read book holds its latest reading itself.
  const all = read ? [{ started: book.dateStarted, finished: book.dateRead }, ...earlier] : earlier
  const remove = (gone: Reading) => {
    changeReading(store, book.id, gone, null)
    setOpen(null)
    toast.show('Reading deleted', { label: 'Undo', run: () => addReading(store, book.id, gone) })
  }
  return (
    <div className="readings">
      {!read && earlier.length > 0 && <h3 id={titleId}>Earlier readings</h3>}
      {all.length > 0 && (
        <table className="readings__table" {...(read ? { 'aria-label': 'Readings' } : { 'aria-labelledby': titleId })}>
          <thead>
            <tr>
              <th scope="col">Started</th>
              <th scope="col">Finished</th>
              <th scope="col" />
            </tr>
          </thead>
          <tbody>
            {all.map((r, i) => (
              <tr key={i}>
                <td className={r.started === null ? 'readings__none' : undefined}>{dayOf(r.started)}</td>
                <td className={r.finished === null ? 'readings__none' : undefined}>{dayOf(r.finished)}</td>
                <td>
                  <button
                    type="button" className="club-link"
                    aria-label={r.finished === null ? 'Change: finish date not set' : `Change: Finished ${formatDay(r.finished)}`}
                    onClick={() => setOpen(r)}
                  >
                    Change
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <button type="button" className="club-invite readings__add" onClick={() => setOpen('add')}>
        <span aria-hidden="true"><Icon name="plus" /></span>Add an earlier reading
      </button>
      {open === 'add' && <ReadingDays reading={null} onSave={(next) => addReading(store, book.id, next)} onClose={() => setOpen(null)} />}
      {open !== null && open !== 'add' && (
        <ReadingDays
          reading={open} onSave={(next) => changeReading(store, book.id, open, next)}
          onDelete={earlier.length > 0 ? () => remove(open) : undefined} onClose={() => setOpen(null)}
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
