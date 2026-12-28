import { useEffect, useId, useState, useSyncExternalStore, type FormEvent } from 'react'
import { answered, isAway, onAway } from '../auth/idle'
import { dayText, parseDay } from '../book/parse'
import { parseProgress, type ProgressInput } from '../book/progress'
import { Icon } from '../clubs/ClubUi'
import { Dialog } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import type { Book } from '../sync/model'
import { isOffline, type LibraryStore } from '../sync/store'
import { bookToAskAbout, placeText, whereItStopped } from './askAbout'

type Answers = {
  onProgress: (book: Book, input: ProgressInput) => void
  /** Finished on [day] (local midnight), today (as every other "Read"), or on a day that isn't known (null). */
  onFinished: (book: Book, day: number | null) => void
  onStopped: (book: Book) => void
}

/**
 * After a break of two weeks or more, home asks once about the book last being read. Any answer closes it, and so does
 * a change to its place or status anywhere else.
 */
export function WelcomeBack({ store, ...answers }: { store: LibraryStore } & Answers) {
  const away = useSyncExternalStore(onAway, isAway)
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const pulled = useSyncExternalStore(store.subscribe, () => store.hasPulled)
  const offline = useSyncExternalStore(store.subscribe, () => isOffline(store.status))
  const [asking, setAsking] = useState<'page' | 'day' | null>(null)

  // Another device may have moved the book on: nothing is asked before the cloud answered (or can't).
  const updatedAt = (id: string) => {
    const { status = 0, current_page = 0, progress_percent = 0 } = store.bookTimes(id)
    return Math.max(status, current_page, progress_percent)
  }
  const now = Date.now()
  const book = away && (pulled || offline) ? bookToAskAbout(books, updatedAt, now) : null
  const nothingToAsk = away && pulled && book === null
  useEffect(() => {
    if (nothingToAsk) answered()
  }, [nothingToAsk])
  if (!book) return null

  const answer = (save: () => void) => {
    setAsking(null)
    answered()
    save()
  }
  return (
    <section className="welcome" aria-labelledby="welcome-title">
      <CoverImage book={book} className="welcome__cover" />
      <div className="welcome__text">
        <h2 id="welcome-title">Still reading {book.title}?</h2>
        <p>{whereItStopped(book, updatedAt(book.id), now)}</p>
      </div>
      <div className="welcome__answers">
        <button type="button" className="primary" onClick={() => setAsking('page')}>Still reading</button>
        <button type="button" onClick={() => setAsking('day')}>Finished</button>
        <button type="button" onClick={() => answer(() => answers.onStopped(book))}>Stopped</button>
      </div>
      {asking === 'page' && (
        <PageNow
          book={book}
          onSave={(input) => answer(() => answers.onProgress(book, input))}
          onSame={() => answer(() => {})}
          onClose={() => setAsking(null)}
        />
      )}
      {asking === 'day' && (
        <WhenFinished book={book} onFinished={(day) => answer(() => answers.onFinished(book, day))} onClose={() => setAsking(null)} />
      )}
    </section>
  )
}

function PageNow({ book, onSave, onSame, onClose }: { book: Book; onSave: (input: ProgressInput) => void; onSame: () => void; onClose: () => void }) {
  const byPages = book.pageCount !== null && book.pageCount > 0
  const id = useId()
  const start = byPages ? book.currentPage : book.progressPercent
  const [text, setText] = useState(start === null ? '' : String(start))
  const [invalid, setInvalid] = useState(false)
  const save = (e: FormEvent) => {
    e.preventDefault()
    const n = parseProgress(text, byPages)
    if (n === null) setInvalid(true)
    else onSave(byPages ? { page: n } : { percent: n })
  }
  return (
    <Dialog title={book.title} onClose={onClose} sheet>
      <form className="welcome-sheet" onSubmit={save} noValidate>
        <p>{placeText(book) ?? 'No progress yet'}</p>
        <label htmlFor={id}>{byPages ? 'Page now' : 'Percent now'}</label>
        <input
          id={id}
          type="number"
          min={0}
          inputMode="numeric"
          value={text}
          aria-invalid={invalid || undefined}
          onFocus={(e) => e.target.select()}
          onChange={(e) => {
            setText(e.target.value)
            setInvalid(false)
          }}
        />
        {invalid && <small role="alert">{byPages ? 'Type a page number' : 'Type a percentage'}</small>}
        <div className="dialog__actions">
          <button type="button" onClick={onSame}>No change</button>
          <button type="submit" className="primary">Save</button>
        </div>
      </form>
    </Dialog>
  )
}

type When = 'today' | 'another' | 'unknown'
const CHOICES: { when: When; label: string }[] = [
  { when: 'today', label: 'Today' },
  { when: 'another', label: 'Another day' },
  { when: 'unknown', label: "Don't know" },
]

function WhenFinished({ book, onFinished, onClose }: { book: Book; onFinished: (day: number | null) => void; onClose: () => void }) {
  const id = useId()
  const [when, setWhen] = useState<When>('today')
  const [day, setDay] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  const today = dayText(Date.now())
  const finish = () => {
    if (when === 'today') return onFinished(Date.now())
    if (when === 'unknown') return onFinished(null)
    const picked = parseDay(day)
    if (!picked) setProblem('Choose the day, or "Don\'t know".')
    else if (day > today) setProblem('That day is still to come.')
    else onFinished(picked)
  }
  return (
    <Dialog title={`When did you finish ${book.title}?`} onClose={onClose} sheet>
      <div className="welcome-sheet">
        <div className="club-steps">
          {CHOICES.map((c) => (
            <button
              key={c.when}
              type="button"
              className="chip"
              aria-pressed={when === c.when}
              onClick={() => {
                setWhen(c.when)
                setProblem(null)
              }}
            >
              {c.label}
            </button>
          ))}
        </div>
        {when === 'another' && (
          <>
            <label htmlFor={id}>Finished on</label>
            <div className="club-date">
              <Icon name="calendar" />
              <input
                id={id}
                type="date"
                max={today}
                value={day}
                onChange={(e) => {
                  setDay(e.target.value)
                  setProblem(null)
                }}
              />
            </div>
          </>
        )}
        {problem && <small role="alert">{problem}</small>}
        <div className="dialog__actions">
          <button type="button" onClick={onClose}>Cancel</button>
          <button type="button" className="primary" onClick={finish}>Finished</button>
        </div>
      </div>
    </Dialog>
  )
}
