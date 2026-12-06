import { useId, useRef, useState, useSyncExternalStore } from 'react'
import type { LibraryStore } from '../sync/store'
import { activityCards, cardFocus, challengesHref, type ActivityCard, type ChallengeFocus } from '../year/activityCards'
import { countText, pace, paceText, percent, type ChallengeProgress } from '../year/challenge'
import { CHALLENGE_PREFIX, datedPace, datedPaceText, datesText, parseDatedChallenge } from '../year/datedChallenge'

function GoalEditor({ store, year }: { store: LibraryStore; year: number }) {
  const goal = useSyncExternalStore(store.subscribe, () => store.goal(year))
  const [draft, setDraft] = useState<string | null>(null)

  const commit = () => {
    if (draft === null) return
    setDraft(null)
    const n = Number(draft)
    // An empty or odd value goes back to the saved one.
    if (draft.trim() === '' || !Number.isInteger(n) || n < 0 || n === goal) return
    store.edit('challenges', String(year), { goal: n })
  }

  return (
    <label className="goal">
      <span>Goal</span>
      <input
        type="number"
        min={0}
        aria-label={`${year} goal`}
        value={draft ?? (goal === null ? '' : String(goal))}
        onChange={(e) => setDraft(e.target.value)}
        onBlur={commit}
        onKeyDown={(e) => {
          if (e.key === 'Enter') commit()
          else if (e.key === 'Escape') setDraft(null)
        }}
      />
    </label>
  )
}

/** "22 of 25 books" with the per cent, the bar and [line] under it, as the app's challenge card. */
function Progress({ label, progress, line }: { label: string; progress: ChallengeProgress; line: string }) {
  const { read, goal } = progress
  return (
    <>
      <p className="goal-count">
        <span>{countText(progress)}</span>
        <span>{percent(progress)}%</span>
      </p>
      <span
        className="goal-bar"
        role="progressbar"
        aria-label={`${label} progress`}
        aria-valuemin={0}
        aria-valuemax={goal}
        aria-valuenow={Math.min(read, goal)}
      >
        <span style={{ width: `${String(percent(progress))}%` }} />
      </span>
      <p className="goal-pace">{line}</p>
    </>
  )
}

/** A link to the Challenges page; a plain click goes there in the app, without reloading it. */
function ChallengesLink({ focus, onOpen, children }: { focus?: ChallengeFocus; onOpen?: (focus?: ChallengeFocus) => void; children: string }) {
  return (
    <a
      href={challengesHref(focus)}
      onClick={(e) => {
        if (!onOpen || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
        e.preventDefault()
        onOpen(focus)
      }}
    >
      {children}
    </a>
  )
}

/**
 * A year's challenge, or the invitation to set this year's. This year's keeps its goal editor in the same place
 * whether a goal is set or not, so setting one doesn't take the focus away.
 */
function YearCard({ store, year, progress, today, editable, onOpenChallenges }: {
  store: LibraryStore; year: number; progress: ChallengeProgress | null; today: Date; editable: boolean
  onOpenChallenges?: (focus?: ChallengeFocus) => void
}) {
  return (
    <article className="goal-panel">
      <h3 className="goal-title">
        {progress ? <ChallengesLink focus={year === today.getFullYear() ? undefined : { year }} onOpen={onOpenChallenges}>{`${String(year)} Reading Challenge`}</ChallengesLink> : `Set your ${String(year)} reading goal`}
      </h3>
      {progress ? (
        <Progress label={`${String(year)} goal`} progress={progress} line={paceText(pace(progress, today))} />
      ) : (
        <p className="goal-pace">Choose how many books you want to read this year and follow your progress.</p>
      )}
      {editable && <GoalEditor store={store} year={year} />}
    </article>
  )
}

function Card({ store, card, today, onOpenChallenges }: {
  store: LibraryStore; card: ActivityCard; today: Date; onOpenChallenges?: (focus?: ChallengeFocus) => void
}) {
  const thisYear = today.getFullYear()
  if (card.kind === 'invite') return <YearCard store={store} year={card.year} progress={null} today={today} editable onOpenChallenges={onOpenChallenges} />
  if (card.kind === 'year') {
    const { year } = card.progress
    return <YearCard store={store} year={year} progress={card.progress} today={today} editable={year === thisYear} onOpenChallenges={onOpenChallenges} />
  }
  const { challenge: c, read } = card
  return (
    <article className="goal-panel">
      <h3 className="goal-title">
        <ChallengesLink focus={cardFocus(card, thisYear)} onOpen={onOpenChallenges}>{c.name}</ChallengesLink>
      </h3>
      <Progress
        label={c.name}
        progress={{ year: thisYear, goal: c.goal, read }}
        line={`${datesText(c)} · ${datedPaceText(c, datedPace(c, read, today))}`}
      />
    </article>
  )
}

const cardKey = (card: ActivityCard) =>
  card.kind === 'invite' ? `year-${String(card.year)}` : card.kind === 'year' ? `year-${String(card.progress.year)}` : `dated-${card.challenge.id}`

/** Every reading challenge, one card at a time, as the app's "Your reading activity": slide or step between them. */
export function ReadingActivity({ store, today, onOpenChallenges }: {
  store: LibraryStore; today: Date; onOpenChallenges?: (focus?: ChallengeFocus) => void
}) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  // goals() is a new list each time, the challenges with dates are synced preferences: compared by their contents.
  const goalsText = useSyncExternalStore(store.subscribe, () => JSON.stringify(store.goals()))
  const datedText = useSyncExternalStore(store.subscribe, () =>
    JSON.stringify(store.prefKeys(CHALLENGE_PREFIX).sort().map((key) => [key, store.pref(key) ?? ''])),
  )
  const dated = (JSON.parse(datedText) as [string, string][]).flatMap(([key, value]) => parseDatedChallenge(key, value) ?? [])
  const cards = activityCards(today, books, JSON.parse(goalsText) as { year: number; goal: number }[], dated)
  const titleId = useId()
  const track = useRef<HTMLUListElement>(null)
  const [index, setIndex] = useState(0)
  const at = Math.min(index, cards.length - 1)
  const many = cards.length > 1

  // One card's width with the gap after it.
  const step = () => {
    const el = track.current
    if (!el) return 0
    const [a, b] = Array.from(el.children) as HTMLElement[]
    return a && b ? b.offsetLeft - a.offsetLeft : el.clientWidth
  }
  const onScroll = () => {
    const s = step()
    if (s > 0 && track.current) setIndex(Math.round(track.current.scrollLeft / s))
  }
  const go = (by: 1 | -1) => track.current?.scrollBy({ left: by * step() })

  return (
    <section className="activity" aria-labelledby={titleId}>
      <div className="activity__head">
        <h2 id={titleId}>Your reading activity</h2>
        {many && (
          <div className="activity__nav">
            <button type="button" aria-label="Previous" disabled={at === 0} onClick={() => go(-1)}>‹</button>
            <button type="button" aria-label="Next" disabled={at === cards.length - 1} onClick={() => go(1)}>›</button>
          </div>
        )}
      </div>
      <ul ref={track} className={many ? 'activity__track activity__track--many' : 'activity__track'} onScroll={onScroll}>
        {cards.map((card) => (
          <li key={cardKey(card)}>
            <Card store={store} card={card} today={today} onOpenChallenges={onOpenChallenges} />
          </li>
        ))}
      </ul>
      {many && (
        <div className="activity__dots" data-testid="activity-dots" role="img" aria-label={`Challenge ${String(at + 1)} of ${String(cards.length)}`}>
          {cards.map((card, i) => <span key={cardKey(card)} className={i === at ? 'is-on' : undefined} />)}
        </div>
      )}
    </section>
  )
}
