import { useMemo, useState, useSyncExternalStore, type FormEvent } from 'react'
import { Dialog } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import type { LibraryStore } from '../sync/store'
import { countText, goalProblem, pace, paceText, percent, readIn, readWithoutDate, type ChallengeProgress } from './challenge'
import {
  CHALLENGE_PREFIX, datedPace, datedPaceText, datedProblem, datesText, parseDatedChallenge, readBetween, storedDatedChallenge,
  type DatedChallenge,
} from './datedChallenge'

type Props = {
  store: LibraryStore
  /** What day it is. */
  today?: () => Date
  onOpen: (id: string) => void
  /** Opens a year's books and figures. */
  onOpenYear: (year: number) => void
}

/** What the goal dialog is doing: a new challenge asks for the year too. */
type Editing = { year: number; goal: number | null; isNew: boolean }

/** A new challenge is for a year or between two dates. */
function KindChoice({ dates, onChange }: { dates: boolean; onChange: (dates: boolean) => void }) {
  return (
    <fieldset className="dialog__choice">
      <legend>Challenge for</legend>
      <label>
        <input type="radio" name="challenge-kind" checked={!dates} onChange={() => onChange(false)} /> A year
      </label>
      <label>
        <input type="radio" name="challenge-kind" checked={dates} onChange={() => onChange(true)} /> Dates
      </label>
    </fieldset>
  )
}

/** A challenge between two dates: new ([challenge] null) or one being edited. */
function DatedDialog({
  challenge, onSave, onRemove, onYear, onClose,
}: {
  challenge: DatedChallenge | null
  onSave: (fields: Omit<DatedChallenge, 'id'>) => void
  onRemove: (() => void) | null
  /** A new one: switches to a year's challenge. */
  onYear: (() => void) | null
  onClose: () => void
}) {
  const [name, setName] = useState(challenge?.name ?? '')
  const [start, setStart] = useState(challenge?.start ?? '')
  const [end, setEnd] = useState(challenge?.end ?? '')
  const [goal, setGoal] = useState(challenge === null ? '' : String(challenge.goal))
  const [problem, setProblem] = useState<string | null>(null)
  const submit = (e: FormEvent) => {
    e.preventDefault()
    const result = datedProblem(name, goal, start, end)
    if ('problem' in result) setProblem(result.problem)
    else onSave(result)
  }
  return (
    <Dialog title={challenge === null ? 'New challenge' : `Edit ${challenge.name}`} onClose={onClose}>
      <form onSubmit={submit} noValidate>
        {onYear && <KindChoice dates onChange={(dates) => !dates && onYear()} />}
        <label className="dialog__field">
          Name
          <input value={name} maxLength={60} placeholder="Summer reading" onChange={(e) => setName(e.target.value)} />
        </label>
        <div className="dialog__row">
          <label className="dialog__field">
            From
            <input type="date" value={start} onChange={(e) => setStart(e.target.value)} />
          </label>
          <label className="dialog__field">
            To
            <input type="date" value={end} min={start || undefined} onChange={(e) => setEnd(e.target.value)} />
          </label>
        </div>
        <label className="dialog__field">
          Books to read
          <input inputMode="numeric" value={goal} onChange={(e) => setGoal(e.target.value)} />
        </label>
        {problem && <p className="error" role="alert">{problem}</p>}
        <div className="dialog__actions">
          {onRemove && <button type="button" className="danger" onClick={onRemove}>Remove</button>}
          <button type="button" className="quiet" onClick={onClose}>Cancel</button>
          <button type="submit">Save</button>
        </div>
      </form>
    </Dialog>
  )
}

function GoalDialog({
  edit, thisYear, onSave, onRemove, onDates, onClose,
}: {
  edit: Editing
  thisYear: number
  onSave: (year: number, goal: number) => void
  onRemove: (() => void) | null
  /** A new one: switches to a challenge between dates. */
  onDates: () => void
  onClose: () => void
}) {
  const [year, setYear] = useState(String(edit.year))
  const [goal, setGoal] = useState(edit.goal === null ? '' : String(edit.goal))
  const [problem, setProblem] = useState<string | null>(null)
  const title = edit.isNew ? 'New challenge' : edit.goal === null ? `Set ${edit.year} goal` : `Edit ${edit.year} goal`
  const submit = (e: FormEvent) => {
    e.preventDefault()
    const result = goalProblem(year, goal, thisYear)
    if ('problem' in result) setProblem(result.problem)
    else onSave(result.year, result.goal)
  }
  return (
    <Dialog title={title} onClose={onClose}>
      <form onSubmit={submit} noValidate>
        {edit.isNew && <KindChoice dates={false} onChange={(dates) => dates && onDates()} />}
        {edit.isNew && (
          <label className="dialog__field">
            Year
            <input inputMode="numeric" value={year} onChange={(e) => setYear(e.target.value)} />
          </label>
        )}
        <label className="dialog__field">
          Books to read
          <input inputMode="numeric" value={goal} onChange={(e) => setGoal(e.target.value)} />
        </label>
        {problem && <p className="error" role="alert">{problem}</p>}
        <div className="dialog__actions">
          {onRemove && <button type="button" className="danger" onClick={onRemove}>Remove</button>}
          <button type="button" className="quiet" onClick={onClose}>Cancel</button>
          <button type="submit">Save</button>
        </div>
      </form>
    </Dialog>
  )
}

/** Yearly reading challenges and the books read toward them, as in the app's "Your reading activity". */
export function ChallengesPage({ store, today = () => new Date(), onOpen, onOpenYear }: Props) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  // goals() is a new list each time: compared by its contents.
  const goalsText = useSyncExternalStore(store.subscribe, () => JSON.stringify(store.goals()))
  const goals = useMemo(
    () => (JSON.parse(goalsText) as { year: number; goal: number }[]).filter((g) => g.goal > 0),
    [goalsText],
  )
  const [editing, setEditing] = useState<Editing | null>(null)
  // A challenge between dates being made (null) or edited; undefined when none is.
  const [editingDates, setEditingDates] = useState<DatedChallenge | null | undefined>(undefined)
  // Each is a synced preference: compared by their keys and values.
  const datedText = useSyncExternalStore(store.subscribe, () =>
    JSON.stringify(store.prefKeys(CHALLENGE_PREFIX).sort().map((key) => [key, store.pref(key) ?? ''])),
  )
  const dated = useMemo(
    () =>
      (JSON.parse(datedText) as [string, string][])
        .flatMap(([key, value]) => parseDatedChallenge(key, value) ?? [])
        .sort((a, b) => (a.end === b.end ? a.start.localeCompare(b.start) : b.end.localeCompare(a.end))),
    [datedText],
  )
  const date = today()
  const thisYear = date.getFullYear()
  const base = import.meta.env.BASE_URL

  const progressOf = (year: number, goal: number): ChallengeProgress => ({ year, goal, read: readIn(books, year).length })
  const goalNow = goals.find((g) => g.year === thisYear)
  const current = goalNow ? progressOf(thisYear, goalNow.goal) : null
  const others = goals.filter((g) => g.year !== thisYear).sort((a, b) => b.year - a.year).map((g) => progressOf(g.year, g.goal))
  const readNow = readIn(books, thisYear)
  const undated = readWithoutDate(books).length

  const save = (year: number, goal: number) => {
    store.edit('challenges', String(year), { goal })
    setEditing(null)
  }
  const saveDated = (id: string, fields: Omit<DatedChallenge, 'id'>) => {
    store.setPref(CHALLENGE_PREFIX + id, storedDatedChallenge({ id, ...fields }))
    setEditingDates(undefined)
  }

  return (
    <main className="challenges-page">
      <h1>Reading challenges</h1>

      <section className="challenge-card" aria-labelledby="challenge-now">
        <h2 id="challenge-now">{thisYear} Reading Challenge</h2>
        {current ? (
          <>
            <p className="challenge-card__count">{countText(current)}</p>
            <div
              className="goal-bar challenge-card__bar"
              role="progressbar"
              aria-label={`${thisYear} challenge progress`}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={percent(current)}
            >
              <span style={{ width: `${percent(current)}%` }} />
            </div>
            <p className="challenge-card__pace">
              <span>{paceText(pace(current, date))}</span>
              <span>{percent(current)}%</span>
            </p>
            <button type="button" aria-label={`Edit ${thisYear} goal`} onClick={() => setEditing({ year: thisYear, goal: current.goal, isNew: false })}>
              Edit goal
            </button>
          </>
        ) : (
          <>
            <p>How many books do you want to read this year?</p>
            <button type="button" className="primary" onClick={() => setEditing({ year: thisYear, goal: null, isNew: false })}>
              Set {thisYear} goal
            </button>
          </>
        )}
      </section>

      <section aria-labelledby="challenge-books">
        <h2 id="challenge-books">Read in {thisYear} · {readNow.length}</h2>
        {readNow.length === 0 ? (
          <p className="community-note">No books finished this year yet.</p>
        ) : (
          <ul className="year-covers" aria-label={`Books read in ${thisYear}`}>
            {readNow.map((b) => (
              <li key={b.id}>
                <a
                  href={`${base}book/${b.id}`}
                  aria-label={b.title}
                  title={b.title}
                  onClick={(e) => {
                    if (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
                    e.preventDefault()
                    onOpen(b.id)
                  }}
                >
                  <CoverImage book={b} className="year-cover" />
                </a>
              </li>
            ))}
          </ul>
        )}
        {undated > 0 && (
          <p className="community-note">
            {undated === 1 ? '1 read book has no finish date' : `${undated} read books have no finish date`}, so{' '}
            {undated === 1 ? 'it counts' : 'they count'} toward no year.
          </p>
        )}
      </section>

      <section aria-labelledby="challenge-others">
        <h2 id="challenge-others">Challenges</h2>
        {others.length === 0 && dated.length === 0 ? (
          <p className="community-note">Your other years' challenges will be listed here.</p>
        ) : (
          <ul className="challenge-list">
            {dated.map((c) => {
              const read = readBetween(books, c).length
              return (
                <li key={c.id}>
                  <span className="challenge-list__text">
                    <span className="challenge-list__name">{c.name} · {countText({ year: 0, goal: c.goal, read })}</span>
                    <span className="challenge-list__pace">{datesText(c)} · {datedPaceText(c, datedPace(c, read, date))}</span>
                  </span>
                  <button type="button" className="quiet" aria-label={`Edit ${c.name}`} onClick={() => setEditingDates(c)}>
                    Edit
                  </button>
                </li>
              )
            })}
            {others.map((c) => (
              <li key={c.year}>
                <span className="challenge-list__text">
                  <button type="button" className="challenge-list__open" onClick={() => onOpenYear(c.year)}>
                    {c.year} · {countText(c)}
                  </button>
                  <span className="challenge-list__pace">{paceText(pace(c, date))}</span>
                </span>
                <button type="button" className="quiet" aria-label={`Edit ${c.year} goal`} onClick={() => setEditing({ year: c.year, goal: c.goal, isNew: false })}>
                  Edit
                </button>
              </li>
            ))}
          </ul>
        )}
        <button type="button" onClick={() => setEditing({ year: thisYear + 1, goal: null, isNew: true })}>New challenge</button>
      </section>

      {editingDates !== undefined && (
        <DatedDialog
          key={editingDates?.id ?? 'new'}
          challenge={editingDates}
          onSave={(fields) => saveDated(editingDates?.id ?? crypto.randomUUID(), fields)}
          onRemove={editingDates ? () => {
            store.setPref(CHALLENGE_PREFIX + editingDates.id, null)
            setEditingDates(undefined)
          } : null}
          onYear={editingDates === null ? () => {
            setEditingDates(undefined)
            setEditing({ year: thisYear + 1, goal: null, isNew: true })
          } : null}
          onClose={() => setEditingDates(undefined)}
        />
      )}

      {editing && (
        <GoalDialog
          key={`${editing.year}:${String(editing.isNew)}`}
          edit={editing}
          thisYear={thisYear}
          onSave={save}
          onRemove={editing.goal !== null ? () => {
            store.remove('challenges', String(editing.year))
            setEditing(null)
          } : null}
          onDates={() => {
            setEditing(null)
            setEditingDates(null)
          }}
          onClose={() => setEditing(null)}
        />
      )}
    </main>
  )
}
