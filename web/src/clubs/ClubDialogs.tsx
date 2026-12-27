import { useId, useRef, useState, type ReactNode, type RefObject } from 'react'
import type { Lookup } from '../add/lookup'
import { FriendPicker } from '../community/FriendPicker'
import type { FeedBook } from '../community/model'
import { CommunityCover, Dialog, LoadError } from '../community/ui'
import { useFriends } from '../community/useFriends'
import { CoverImage } from '../covers/CoverImage'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { BookPicker } from './BookPicker'
import { Icon } from './ClubUi'
import { MAX_CLUB_NAME, MAX_CLUB_PEOPLE, type Club, type Reading } from './model'
import { addDays, addMonths, ALREADY_LISTED, ALREADY_READING, CLUB_FULL, clubMessage, goesOnText, HALF_DATE, localDay, membersText, NOT_SHARED, SHOW_COVER, startedText } from './text'
import { useChosen } from './useChosen'

type Doing = Parameters<typeof clubMessage>[1]

/** Runs a dialog's action once at a time; a failure is shown in the dialog, which stays open. */
function useSend(doing: Doing) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const send = async (run: () => Promise<void>) => {
    setBusy(true)
    setError(null)
    try {
      await run()
    } catch (e) {
      setError(clubMessage(e, doing))
    }
    setBusy(false)
  }
  return { busy, error, setError, send }
}

const Problem = ({ text }: { text: string | null }) => text && <p className="error" role="alert">{text}</p>

/** The dates the server takes. */
const validDay = (day: string) => day >= '2000-01-01' && day <= '2200-01-01'

/** The book a dialog is about, with my library's cover when it is [mine]. */
function SheetBook({ book, mine, children }: { book: FeedBook; mine?: Book; children?: ReactNode }) {
  return (
    <div className="club-sheet-book">
      {mine
        ? <CoverImage book={mine} className="community-cover club-cover club-cover--sheet" />
        : <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} className="club-cover club-cover--sheet" />}
      <div>
        <h3>{book.title}</h3>
        {book.authors && <p className="club-soft">{book.authors}</p>}
        {children}
      </div>
    </div>
  )
}

/** A book marked "Don't share" keeps its cover photo to itself, unless its reader lets the club see it. */
function AskCover({ show, onChange }: { show: boolean; onChange: (show: boolean) => void }) {
  return (
    <div className="club-ask-cover">
      <p>{NOT_SHARED}</p>
      <label className="switch-row">
        <span>{SHOW_COVER}</span>
        <input type="checkbox" role="switch" checked={show} onChange={(e) => onChange(e.target.checked)} />
      </label>
    </div>
  )
}

/**
 * Suggests a book from my library or from a search. [suggest] answers false when it is already on the list. For a book of
 * mine that [asksCover], a step more asks whether the club sees its cover.
 */
export function SuggestBook({ store, lookup, asksCover, suggest, onClose }: {
  store: LibraryStore
  lookup: Lookup
  asksCover: (id: string) => boolean
  suggest: (book: FeedBook, id: string | null, showCover: boolean) => Promise<boolean>
  onClose: () => void
}) {
  const { busy, error, setError, send } = useSend('suggest')
  const [asking, setAsking] = useState<{ book: FeedBook; mine: Book } | null>(null)
  const [showCover, setShowCover] = useState(true)
  const go = (book: FeedBook, id: string | null, show = false) => void send(async () => {
    if (await suggest(book, id, show)) onClose()
    else setError(ALREADY_LISTED)
  })
  if (asking) {
    return (
      <Dialog title="Suggest a book" onClose={onClose} sheet>
        <SheetBook {...asking} />
        <AskCover show={showCover} onChange={setShowCover} />
        <Problem text={error} />
        <div className="dialog__actions">
          <button type="button" onClick={onClose}>Cancel</button>
          <button type="button" className="primary" disabled={busy} onClick={() => go(asking.book, asking.mine.id, showCover)}>Suggest</button>
        </div>
      </Dialog>
    )
  }
  return (
    <Dialog title="Suggest a book" onClose={onClose} sheet>
      <Problem text={error} />
      <BookPicker
        store={store}
        lookup={lookup}
        disabled={busy}
        onPick={(book, id) => {
          const mine = id !== null && asksCover(id) ? store.book(id) : null
          if (mine) setAsking({ book, mine })
          else go(book, id)
        }}
      />
      <div className="dialog__actions"><button type="button" onClick={onClose}>Cancel</button></div>
    </Dialog>
  )
}

/** Chooses one of my own books; with [details], also when I have it twice. */
export function ChooseMine({
  title, store, details = false, onPick, onClose,
}: { title: string; store: LibraryStore; details?: boolean; onPick: (book: FeedBook, id: string) => void; onClose: () => void }) {
  return (
    <Dialog title={title} onClose={onClose} sheet>
      <BookPicker store={store} details={details} onPick={(book, id) => id !== null && onPick(book, id)} />
      <div className="dialog__actions"><button type="button" onClick={onClose}>Cancel</button></div>
    </Dialog>
  )
}

/** A browser gives "" also for a date with an empty day, month or year; that is not the same as no date. */
const halfTyped = (field: RefObject<HTMLInputElement>) => field.current?.validity.badInput === true

/** The day to finish by, with ways to set it without the calendar. "" is no day. */
function FinishField({ field, label, day, onChange, steps }: {
  field: RefObject<HTMLInputElement>
  label: string
  day: string
  onChange: (day: string) => void
  /** What each button sets it to; one that is a choice, not a step, says when it is the one chosen. */
  steps: { label: string; day: string; chosen?: boolean }[]
}) {
  const id = useId()
  return (
    <div className="club-finish">
      <label htmlFor={id}>{label}</label>
      <div className="club-date">
        <Icon name="calendar" />
        <input ref={field} id={id} type="date" value={day} onChange={(e) => onChange(e.target.value)} />
        {day !== '' && <button type="button" className="club-link" onClick={() => onChange('')}>Remove</button>}
      </div>
      <div className="club-steps">
        {steps.map((s) => <button key={s.label} type="button" className="chip" aria-pressed={s.chosen} onClick={() => onChange(s.day)}>{s.label}</button>)}
      </div>
    </div>
  )
}

/**
 * Starts reading [book] ([mine] in my library), with a date if wanted, beside the [others] being read. [start] answers
 * false when it is one of them. With [asksCover], it also asks whether the club sees the book's cover.
 */
export function StartReading({ book, mine, asksCover, others, start, onClose }: {
  book: FeedBook
  mine?: Book
  asksCover: boolean
  others: Reading[]
  start: (finish: string | null, showCover: boolean) => Promise<boolean>
  onClose: () => void
}) {
  const [day, setDay] = useState('')
  const [showCover, setShowCover] = useState(true)
  const field = useRef<HTMLInputElement>(null)
  const { busy, error, setError, send } = useSend('read')
  const confirm = () => {
    if (halfTyped(field)) return setError(HALF_DATE)
    void send(async () => {
      if (!(await start(day === '' ? null : day, showCover))) setError(ALREADY_READING)
    })
  }
  const today = localDay(new Date())
  const goesOn = goesOnText(others.map((r) => r.book.title))
  const steps = [['2 weeks', addDays(today, 14)], ['1 month', addMonths(today, 1)], ['2 months', addMonths(today, 2)]]
  return (
    <Dialog title="Start reading" onClose={onClose} sheet>
      <SheetBook book={book} mine={mine}>
        {book.pages !== null && <p className="club-soft club-sheet-book__pages">{book.pages} pages</p>}
      </SheetBook>
      <FinishField field={field} label="Finish by (optional)" day={day} onChange={setDay} steps={steps.map(([label, d]) => ({ label, day: d, chosen: d === day }))} />
      {goesOn && (
        <div className="club-goes-on">
          <CommunityCover title={others[0].book.title} authors="" url={others[0].book.coverUrl} className="club-cover club-cover--tiny" />
          <p>{goesOn}</p>
        </div>
      )}
      {asksCover && <AskCover show={showCover} onChange={setShowCover} />}
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || (day !== '' && !validDay(day))} onClick={confirm}>
          Start reading
        </button>
      </div>
    </Dialog>
  )
}

/** The organiser's choices about a reading: its date, or ending it. Never the book itself. */
export function EditReading({ reading, members, save, onFinish, onLater, onClose }: {
  reading: Reading
  members: number
  save: (day: string | null) => Promise<void>
  onFinish: () => void
  onLater: () => void
  onClose: () => void
}) {
  const before = reading.finishBy ?? ''
  const [day, setDay] = useState(before)
  const field = useRef<HTMLInputElement>(null)
  const { busy, error, setError, send } = useSend('open')
  const confirm = () => {
    if (halfTyped(field)) setError(HALF_DATE)
    else if (day === before) onClose()
    else void send(() => save(day === '' ? null : day))
  }
  const { title, authors, coverUrl } = reading.book
  const today = new Date()
  const from = validDay(day) ? day : localDay(today)
  return (
    <Dialog title="Edit reading" onClose={onClose} sheet>
      <div className="club-sheet-book">
        <CommunityCover title={title} authors={authors} url={coverUrl} className="club-cover club-cover--small" />
        <div>
          <h3>{title}</h3>
          <p className="club-soft">{startedText(reading.startedAt, today)}, {membersText(members)}</p>
        </div>
      </div>
      <FinishField
        field={field} label="Finish by" day={day} onChange={setDay}
        steps={[{ label: '+ 1 week', day: addDays(from, 7) }, { label: '+ 2 weeks', day: addDays(from, 14) }, { label: '+ 1 month', day: addMonths(from, 1) }]}
      />
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || (day !== '' && !validDay(day))} onClick={confirm}>Save</button>
      </div>
      <div className="club-options">
        <button type="button" disabled={busy} onClick={onFinish}>
          <Icon name="check" /><span><strong>Finish reading</strong> <span className="club-soft">{title} goes to the "Read together" shelf.</span></span>
        </button>
        <button type="button" disabled={busy} onClick={onLater}>
          <Icon name="undo" /><span><strong>Read it later</strong> <span className="club-soft">{title} goes back to "Suggested books".</span></span>
        </button>
      </div>
    </Dialog>
  )
}

export function RenameClub({ name: old, save, onClose }: { name: string; save: (name: string) => Promise<void>; onClose: () => void }) {
  const [name, setName] = useState(old)
  const { busy, error, send } = useSend('open')
  return (
    <Dialog title="Rename club" onClose={onClose} sheet>
      <label className="dialog__field">
        Name
        <input value={name} maxLength={MAX_CLUB_NAME} onChange={(e) => setName(e.target.value)} />
      </label>
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || name.trim() === ''} onClick={() => void send(() => save(name))}>Save</button>
      </div>
    </Dialog>
  )
}

/** Invites friends who are neither in the club nor invited. */
export function InviteFriends({ club, invite, onClose }: { club: Club; invite: (friends: string[]) => Promise<void>; onClose: () => void }) {
  const { data, error: friendsError, loading, reload } = useFriends()
  const here = new Set(club.members.map((m) => m.person.id))
  const friends = data?.filter((p) => !here.has(p.id))
  const room = Math.max(0, MAX_CLUB_PEOPLE - club.members.length)
  const { chosen, toggle } = useChosen(room)
  const { busy, error, send } = useSend('invite')
  return (
    <Dialog title="Invite friends" onClose={onClose} sheet>
      {loading && !data && <p className="loading-inline">Loading friends…</p>}
      {friendsError && !data && <LoadError message={friendsError} onRetry={reload} />}
      {data?.length === 0 && <p className="empty">Add friends in Community to invite them.</p>}
      {data && data.length > 0 && friends?.length === 0 && <p className="empty">All your friends are already here.</p>}
      {friends && friends.length > 0 && <FriendPicker friends={friends} chosen={chosen} onToggle={toggle} max={room} />}
      {chosen.size >= room && <p className="field-hint">{CLUB_FULL}</p>}
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || chosen.size === 0} onClick={() => void send(() => invite([...chosen]))}>
          {busy ? 'Sending…' : 'Send invitations'}
        </button>
      </div>
    </Dialog>
  )
}
