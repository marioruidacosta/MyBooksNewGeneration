import { useMemo, useState, useSyncExternalStore, type FormEvent } from 'react'
import { Dialog } from '../community/ui'
import { useToast } from '../ui/toastContext'
import { OwlPicture } from '../brand/OwlPicture'
import { CoverImage } from '../covers/CoverImage'
import { useEveryReading } from '../readings/useEveryReading'
import type { LibraryStore } from '../sync/store'
import { countText, goalProblem, pace, paceText, percent, readIn, readWithoutDate, type ChallengeProgress } from './challenge'
import {
  CHALLENGE_PREFIX, dayOf, datedPace, datedPaceText, datedProblem, datesText, isArchived, isArchivedYear, parseDatedChallenge,
  readBetween, storedDatedChallenge, type DatedChallenge,
} from './datedChallenge'
import type { ChallengeFocus } from './activityCards'
import { readingStats, statsYears } from './readingStats'
import { StatsSection } from './StatsSection'

export type { ChallengeFocus }

type Props = {
  store: LibraryStore
  /** What day it is. */
  today?: () => Date
  onOpen: (id: string) => void
  /** Opens another challenge's page (from the Challenges list). */
  onOpenChallenge: (focus: ChallengeFocus) => void
  /** Opens a year's review ("Your 2026 in review"). */
  onOpenReview: (year: number) => void
  /** The challenge to open on (a card tapped in the Library); today's when left out or no longer there. */
  focus?: ChallengeFocus
}

/** What the goal dialog is doing: a new challenge asks for the year too. */
type Editing = { year: number; goal: number | null; isNew: boolean }

/** The owl beside "Challenge complete!": it hops once when the page opens. */
const DoneOwl = () => <OwlPicture kind="face" move="hop" size={64} className="challenge-card__owl" />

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

/** A year's challenge in a list: opens its page, or its goal to edit. */
function YearRow({ c, date, onOpen, onEdit }: { c: ChallengeProgress; date: Date; onOpen: () => void; onEdit: () => void }) {
  return (
    <li>
      <span className="challenge-list__text">
        <button type="button" className="challenge-list__open" onClick={onOpen}>
          {c.year} · {countText(c)}
        </button>
        <span className="challenge-list__pace">{paceText(pace(c, date))}</span>
      </span>
      <button type="button" className="quiet" aria-label={`Edit ${c.year} goal`} onClick={onEdit}>
        Edit
      </button>
    </li>
  )
}

/** A challenge with dates in a list: opens its page, or the challenge to edit. */
function DatedRow({ c, read, date, onOpen, onEdit }: { c: DatedChallenge; read: number; date: Date; onOpen: () => void; onEdit: () => void }) {
  return (
    <li>
      <span className="challenge-list__text">
        <button type="button" className="challenge-list__open" onClick={onOpen}>
          {c.name} · {countText({ year: 0, goal: c.goal, read })}
        </button>
        <span className="challenge-list__pace">{datesText(c)} · {datedPaceText(c, datedPace(c, read, date))}</span>
      </span>
      <button type="button" className="quiet" aria-label={`Edit ${c.name}`} onClick={onEdit}>
        Edit
      </button>
    </li>
  )
}

/** Yearly reading challenges and the books read toward them, as in the app's "Your reading activity". */
export function ChallengesPage({ store, today = () => new Date(), onOpen, onOpenChallenge, onOpenReview, focus }: Props) {
  const books = useEveryReading(store)
  // goals() is a new list each time: compared by its contents.
  const goalsText = useSyncExternalStore(store.subscribe, () => JSON.stringify(store.goals()))
  const goals = useMemo(
    () => (JSON.parse(goalsText) as { year: number; goal: number }[]).filter((g) => g.goal > 0),
    [goalsText],
  )
  const toast = useToast()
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
  // A challenge no longer there (removed, here or on another device) opens today's.
  const focused = focus && 'challenge' in focus ? (dated.find((c) => c.id === focus.challenge) ?? null) : null
  const shownYear = focus && 'year' in focus ? focus.year : thisYear
  const goalNow = goals.find((g) => g.year === shownYear)
  const current = goalNow ? progressOf(shownYear, goalNow.goal) : null
  // On a challenge with dates no year is the one shown: every year's challenge is another one.
  const otherYears = goals.filter((g) => focused !== null || g.year !== shownYear).sort((a, b) => b.year - a.year).map((g) => progressOf(g.year, g.goal))
  const otherDated = dated.filter((c) => c !== focused)
  const now = dayOf(date.getTime())
  const others = otherYears.filter((c) => !isArchivedYear(c.year, date))
  const listed = otherDated.filter((c) => !isArchived(c, now))
  // Finished ones, newest first by their last day (a year's is 31 December); on the same day the one with dates first.
  const archived = [
    ...otherDated.filter((c) => isArchived(c, now)).map((c) => ({ end: c.end, dated: c, year: null })),
    ...otherYears.filter((c) => isArchivedYear(c.year, date)).map((c) => ({ end: `${String(c.year)}-12-31`, dated: null, year: c })),
  ].sort((a, b) => b.end.localeCompare(a.end) || (a.dated ? 0 : 1) - (b.dated ? 0 : 1))
  const [showArchived, setShowArchived] = useState(false)
  const readNow = focused ? readBetween(books, focused) : readIn(books, shownYear)
  const undated = readWithoutDate(books).length
  const focusedRead = focused ? { year: 0, goal: focused.goal, read: readNow.length } : null
  // The year whose statistics show: the challenge's own until another year's chip is chosen.
  const [statsYear, setStatsYear] = useState<number | null>(null)
  // Year statistics belong to a year's challenge, not to one with dates.
  const stats = focused ? null : readingStats(books, statsYear ?? shownYear)

  const save = (year: number, goal: number) => {
    store.edit('challenges', String(year), { goal })
    setEditing(null)
  }
  const saveDated = (id: string, fields: Omit<DatedChallenge, 'id'>) => {
    store.setPref(CHALLENGE_PREFIX + id, storedDatedChallenge({ id, ...fields }))
    setEditingDates(undefined)
  }

  const row = (c: DatedChallenge) => (
    <DatedRow
      key={c.id} c={c} read={readBetween(books, c).length} date={date}
      onOpen={() => onOpenChallenge({ challenge: c.id })} onEdit={() => setEditingDates(c)}
    />
  )
  const yearRow = (c: ChallengeProgress) => (
    <YearRow
      key={c.year} c={c} date={date}
      onOpen={() => onOpenChallenge({ year: c.year })} onEdit={() => setEditing({ year: c.year, goal: c.goal, isNew: false })}
    />
  )

  return (
    <main className="challenges-page">
      <h1>Reading challenges</h1>

      {focused && focusedRead ? (
        <section className="challenge-card" aria-labelledby="challenge-now">
          <h2 id="challenge-now">{focused.name}</h2>
          <p className="challenge-card__count">{countText(focusedRead)}</p>
          <div
            className="goal-bar challenge-card__bar"
            role="progressbar"
            aria-label={`${focused.name} progress`}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={percent(focusedRead)}
          >
            <span style={{ width: `${percent(focusedRead)}%` }} />
          </div>
          <p className="challenge-card__pace">
            <span>
              {datedPace(focused, focusedRead.read, date).kind === 'complete' && <DoneOwl key={focused.id} />}
              <span>{datesText(focused)} · {datedPaceText(focused, datedPace(focused, focusedRead.read, date))}</span>
            </span>
            <span>{percent(focusedRead)}%</span>
          </p>
          <button type="button" aria-label={`Edit ${focused.name}`} onClick={() => setEditingDates(focused)}>
            Edit challenge
          </button>
        </section>
      ) : (
      <section className="challenge-card" aria-labelledby="challenge-now">
        <h2 id="challenge-now">{shownYear} Reading Challenge</h2>
        {current ? (
          <>
            <p className="challenge-card__count">{countText(current)}</p>
            <div
              className="goal-bar challenge-card__bar"
              role="progressbar"
              aria-label={`${shownYear} challenge progress`}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={percent(current)}
            >
              <span style={{ width: `${percent(current)}%` }} />
            </div>
            <p className="challenge-card__pace">
              <span>
                {pace(current, date).kind === 'complete' && <DoneOwl key={shownYear} />}
                <span>{paceText(pace(current, date))}</span>
              </span>
              <span>{percent(current)}%</span>
            </p>
            <button type="button" aria-label={`Edit ${shownYear} goal`} onClick={() => setEditing({ year: shownYear, goal: current.goal, isNew: false })}>
              Edit goal
            </button>
          </>
        ) : (
          <>
            <p>{shownYear === thisYear ? 'How many books do you want to read this year?' : `How many books do you want to read in ${String(shownYear)}?`}</p>
            <button type="button" className="primary" onClick={() => setEditing({ year: shownYear, goal: null, isNew: false })}>
              Set {shownYear} goal
            </button>
          </>
        )}
      </section>
      )}

      {stats && (
        <section aria-labelledby="challenge-stats">
          <h2 id="challenge-stats">Statistics</h2>
          <StatsSection years={statsYears(books, thisYear)} stats={stats} onYear={setStatsYear} />
          {stats.books > 0 && (
            <button type="button" className="tonal stats__review" onClick={() => onOpenReview(stats.year)}>
              <span aria-hidden="true">✦</span> Your {stats.year} in review
            </button>
          )}
        </section>
      )}

      <section aria-labelledby="challenge-books">
        <h2 id="challenge-books">{focused ? 'Read in this challenge' : `Read in ${String(shownYear)}`} · {readNow.length}</h2>
        {readNow.length === 0 ? (
          <p className="community-note">
            {focused ? 'No books finished between these dates yet.' : shownYear === thisYear ? 'No books finished this year yet.' : `No books finished in ${String(shownYear)}.`}
          </p>
        ) : (
          <ul className="year-covers" aria-label={focused ? `Books read in ${focused.name}` : `Books read in ${String(shownYear)}`}>
            {readNow.map((b) => (
              <li key={`${b.id} ${String(b.dateRead)}`}>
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
        {undated > 0 && !focused && (
          <p className="community-note">
            {undated === 1 ? '1 read book has no finish date' : `${undated} read books have no finish date`}, so{' '}
            {undated === 1 ? 'it counts' : 'they count'} toward no year.
          </p>
        )}
      </section>

      <section aria-labelledby="challenge-others">
        <h2 id="challenge-others">Challenges</h2>
        {others.length === 0 && listed.length === 0 ? (
          <p className="community-note">Your other years' challenges will be listed here.</p>
        ) : (
          <ul className="challenge-list" aria-labelledby="challenge-others">
            {listed.map((c) => row(c))}
            {others.map((c) => yearRow(c))}
          </ul>
        )}
        <div className="challenge-actions">
          <button type="button" onClick={() => setEditing({ year: thisYear + 1, goal: null, isNew: true })}>New challenge</button>
          {archived.length > 0 && (
            <button type="button" aria-expanded={showArchived} onClick={() => setShowArchived((shown) => !shown)}>
              Archived ({archived.length})
            </button>
          )}
        </div>
        {showArchived && archived.length > 0 && (
          <>
            <h3 id="challenge-archived" className="challenge-archived">Archived</h3>
            <ul className="challenge-list" aria-labelledby="challenge-archived">
              {archived.map((a) => (a.dated ? row(a.dated) : a.year && yearRow(a.year)))}
            </ul>
          </>
        )}
      </section>

      {editingDates !== undefined && (
        <DatedDialog
          key={editingDates?.id ?? 'new'}
          challenge={editingDates}
          onSave={(fields) => saveDated(editingDates?.id ?? crypto.randomUUID(), fields)}
          onRemove={editingDates ? () => {
            const gone = editingDates
            store.setPref(CHALLENGE_PREFIX + gone.id, null)
            setEditingDates(undefined)
            toast.show('Challenge removed', { label: 'Undo', run: () => saveDated(gone.id, gone) }, { focus: true })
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
            const { year, goal } = editing
            store.remove('challenges', String(year))
            setEditing(null)
            toast.show('Challenge removed', { label: 'Undo', run: () => save(year, goal ?? 0) }, { focus: true })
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
