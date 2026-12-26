import { useState } from 'react'
import type { Lookup } from '../add/lookup'
import { FriendPicker } from '../community/FriendPicker'
import type { FeedBook } from '../community/model'
import { Dialog, LoadError } from '../community/ui'
import { useFriends } from '../community/useFriends'
import type { LibraryStore } from '../sync/store'
import { BookPicker } from './BookPicker'
import { MAX_CLUB_NAME, MAX_CLUB_PEOPLE, type Club } from './model'
import { ALREADY_LISTED, CLUB_FULL, clubMessage, startOverText } from './text'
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

/** Suggests a book from my library or from a search. [suggest] answers false when it is already on the list. */
export function SuggestBook({
  store, lookup, suggest, onClose,
}: { store: LibraryStore; lookup: Lookup; suggest: (book: FeedBook) => Promise<boolean>; onClose: () => void }) {
  const { busy, error, setError, send } = useSend('suggest')
  return (
    <Dialog title="Suggest a book" onClose={onClose}>
      <Problem text={error} />
      <BookPicker
        store={store}
        lookup={lookup}
        disabled={busy}
        onPick={(book) => void send(async () => {
          if (await suggest(book)) onClose()
          else setError(ALREADY_LISTED)
        })}
      />
      <div className="dialog__actions"><button type="button" className="quiet" onClick={onClose}>Cancel</button></div>
    </Dialog>
  )
}

/** Chooses one of my own books; with [details], also when I have it twice. */
export function ChooseMine({
  title, store, details = false, onPick, onClose,
}: { title: string; store: LibraryStore; details?: boolean; onPick: (book: FeedBook, id: string) => void; onClose: () => void }) {
  return (
    <Dialog title={title} onClose={onClose}>
      <BookPicker store={store} details={details} onPick={(book, id) => id !== null && onPick(book, id)} />
      <div className="dialog__actions"><button type="button" className="quiet" onClick={onClose}>Cancel</button></div>
    </Dialog>
  )
}

/** Starts reading [title], with a date if wanted; says so when it takes [current]'s place. */
export function StartReading({
  title, current, start, onClose,
}: { title: string; current: string | null; start: (finish: string | null) => Promise<void>; onClose: () => void }) {
  const [finish, setFinish] = useState('')
  const { busy, error, send } = useSend('open')
  return (
    <Dialog title="Start reading" onClose={onClose}>
      {current === null ? <p className="suggest-book">{title}</p> : <p>{startOverText(current, title)}</p>}
      <label className="dialog__field">
        Finish by (optional)
        <input type="date" value={finish} onChange={(e) => setFinish(e.target.value)} />
      </label>
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
        <button
          type="button" className="primary" disabled={busy || (finish !== '' && !validDay(finish))}
          onClick={() => void send(() => start(finish === '' ? null : finish))}
        >
          Start reading
        </button>
      </div>
    </Dialog>
  )
}

export function FinishDate({ date, save, onClose }: { date: string | null; save: (date: string | null) => Promise<void>; onClose: () => void }) {
  const [day, setDay] = useState(date ?? '')
  const { busy, error, send } = useSend('open')
  return (
    <Dialog title="Finish date" onClose={onClose}>
      <label className="dialog__field">
        Finish by
        <input type="date" value={day} onChange={(e) => setDay(e.target.value)} />
      </label>
      <Problem text={error} />
      <div className="dialog__actions">
        {date !== null && <button type="button" disabled={busy} onClick={() => void send(() => save(null))}>Remove date</button>}
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || !validDay(day)} onClick={() => void send(() => save(day))}>Save</button>
      </div>
    </Dialog>
  )
}

export function RenameClub({ name: old, save, onClose }: { name: string; save: (name: string) => Promise<void>; onClose: () => void }) {
  const [name, setName] = useState(old)
  const { busy, error, send } = useSend('open')
  return (
    <Dialog title="Rename club" onClose={onClose}>
      <label className="dialog__field">
        Name
        <input value={name} maxLength={MAX_CLUB_NAME} onChange={(e) => setName(e.target.value)} />
      </label>
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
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
    <Dialog title="Invite friends" onClose={onClose}>
      {loading && !data && <p className="loading-inline">Loading friends…</p>}
      {friendsError && !data && <LoadError message={friendsError} onRetry={reload} />}
      {data?.length === 0 && <p className="empty">Add friends in Community to invite them.</p>}
      {data && data.length > 0 && friends?.length === 0 && <p className="empty">All your friends are already here.</p>}
      {friends && friends.length > 0 && <FriendPicker friends={friends} chosen={chosen} onToggle={toggle} max={room} />}
      {chosen.size >= room && <p className="field-hint">{CLUB_FULL}</p>}
      <Problem text={error} />
      <div className="dialog__actions">
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || chosen.size === 0} onClick={() => void send(() => invite([...chosen]))}>
          {busy ? 'Sending…' : 'Send invitations'}
        </button>
      </div>
    </Dialog>
  )
}
