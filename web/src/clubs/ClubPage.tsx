import { useEffect, useState } from 'react'
import { defaultLookup, type Lookup } from '../add/lookup'
import { CommunityError } from '../community/api'
import { NeedsProfile } from '../community/CommunityPage'
import type { FeedBook, Person } from '../community/model'
import { Avatar, CommunityCover, ConfirmDialog, LoadError, PersonRow } from '../community/ui'
import { useCommunity } from '../community/useCommunity'
import { useLoaded } from '../community/useLoaded'
import { useStore } from '../sync/StoreContext'
import { useToast } from '../ui/toastContext'
import type { ClubsApi } from './api'
import { ChooseMine, FinishDate, InviteFriends, RenameClub, StartReading, SuggestBook } from './ClubDialogs'
import type { Club, ClubMember } from './model'
import { addForClub, linkCopy, openClub } from './openClub'
import {
  CLOSE_CLUB, CLUB_CHANGED, clubMessage, copyText, finishBookText, finishText, invitedText, leaveText, membersText, NO_BOOK, NO_COPY, noBookText, PRIVATE_BOOK,
  PROGRESS_SEEN, progressText, removeText,
} from './text'

type Start = { suggestion: number } | { book: FeedBook }
type Open =
  | { name: 'suggest' | 'choose-start' | 'choose-copy' | 'date' | 'finish' | 'invite' | 'rename' | 'leave' | 'close' }
  | { name: 'start'; title: string; what: Start }
  | { name: 'remove'; person: Person }

/** A member's line in the current reading: "You" for me, and a bar where the percentage is known. */
function Reader({ member, me }: { member: ClubMember; me: string }) {
  const { person, progress } = member
  const name = person.id === me ? 'You' : person.displayName
  return (
    <li className="club-reader">
      <Avatar person={person} size={32} />
      <span className="club-reader__name">{name}</span>
      {progress && <span className="club-reader__text">{progressText(progress)}</span>}
      {progress && progress.percent !== null && (
        <span className="feed-progress club-reader__bar" role="progressbar" aria-label={name} aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress.percent}>
          <span style={{ width: `${progress.percent}%` }} />
        </span>
      )}
    </li>
  )
}

function View({ club, clubs, lookup, reload, onChanged, busy }: {
  club: Club
  clubs: ClubsApi
  lookup: Lookup
  reload: () => void
  /** Someone else changed the club under this page. */
  onChanged: () => void
  busy: boolean
}) {
  const { api, nav } = useCommunity()
  const store = useStore()
  const toast = useToast()
  const [open, setOpen] = useState<Open | null>(null)
  const [acting, setActing] = useState(false)
  const [copyProblem, setCopyProblem] = useState<string | null>(null)
  const { current, organiser } = club
  const joined = club.members.filter((m) => m.joined)
  const close = () => setOpen(null)
  const waiting = busy || acting
  const myCopy = current && copyText(current.book.title, store.books().find((b) => b.id === current.copy)?.title)

  /** Runs an action and shows the club after it. False when what it was about is gone; other failures are thrown. */
  const act = async (run: () => Promise<unknown>): Promise<boolean> => {
    try {
      await run()
    } catch (e) {
      if (!(e instanceof CommunityError) || e.kind !== 'not_available') throw e
      close()
      onChanged()
      return false
    }
    reload()
    return true
  }
  /** As [act], for a dialog: it closes when done. */
  const finish = async (run: () => Promise<unknown>) => {
    if (await act(run)) close()
  }
  /** As [act], for a button on the page. */
  const tap = async (run: () => Promise<unknown>, onError: (e: unknown) => void = (e) => toast.show(clubMessage(e, 'open'))) => {
    setActing(true)
    try {
      await act(run)
    } catch (e) {
      onError(e)
    }
    setActing(false)
  }
  const link = (run: () => Promise<void>) => {
    setCopyProblem(null)
    void tap(run, (e) => setCopyProblem(clubMessage(e, 'link')))
  }
  /** Leaving or closing: there is no club to show after it. */
  const goAway = async (run: () => Promise<void>) => {
    try {
      await run()
    } catch (e) {
      if (!(e instanceof CommunityError) || e.kind !== 'not_available') throw e
      onChanged()
      return
    }
    nav.openFeed()
  }

  return (
    <>
      <div className="club-head">
        <h1>{club.name}</h1>
        <p className="community-note">{membersText(joined.length)}</p>
      </div>

      {current ? (
        <section className="club-current" aria-label="Being read now">
          <div className="club-current__book">
            <CommunityCover title={current.book.title} authors={current.book.authors} url={current.book.coverUrl} className="club-current__cover" />
            <div className="club-current__text">
              <h2>{current.book.title}</h2>
              {current.book.authors && <p className="club-current__authors">{current.book.authors}</p>}
              {current.finishBy && <p>{finishText(current.finishBy, new Date())}</p>}
              {current.excluded && !current.shown ? <p>{PRIVATE_BOOK}</p> : <p>{PROGRESS_SEEN}</p>}
              {current.excluded && (
                <button type="button" disabled={waiting} onClick={() => void tap(() => clubs.showProgress(current.id, !current.shown))}>
                  {current.shown ? 'Hide my progress' : 'Show my progress'}
                </button>
              )}
            </div>
          </div>
          <div className="club-copy">
            {current.copy === null && <p>{NO_COPY}</p>}
            {myCopy && <p>{myCopy}</p>}
            {copyProblem && <p className="error" role="alert">{copyProblem}</p>}
            <span className="club-actions">
              {current.copy === null && (
                <button type="button" className="primary" disabled={waiting} onClick={() => link(() => addForClub(clubs, store, current))}>Add to my library</button>
              )}
              <button type="button" className={current.copy === null ? undefined : 'quiet'} disabled={waiting} onClick={() => setOpen({ name: 'choose-copy' })}>
                {current.copy === null ? 'Choose my copy' : 'Use another copy'}
              </button>
            </span>
          </div>
          <ul className="club-readers">{joined.map((m) => <Reader key={m.person.id} member={m} me={api.me} />)}</ul>
        </section>
      ) : (
        <section className="club-current" aria-label="Being read now">
          <h2>{NO_BOOK}</h2>
          <p className="community-note">{noBookText(club)}</p>
        </section>
      )}
      {organiser && (
        <div className="club-actions">
          {current && (
            <>
              <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'date' })}>
                {current.finishBy === null ? 'Set a finish date' : 'Change finish date'}
              </button>
              <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'finish' })}>Finish reading</button>
            </>
          )}
          <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'choose-start' })}>{current ? 'Start another book' : 'Start a book'}</button>
        </div>
      )}

      <section aria-labelledby="club-suggestions">
        <div className="clubs__head">
          <h2 id="club-suggestions">Suggested books</h2>
          <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'suggest' })}>Suggest a book</button>
        </div>
        {club.suggestions.length === 0 && <p className="community-note">No suggestions yet.</p>}
        <ul className="club-list">
          {club.suggestions.map(({ id, book, by }) => (
            <li key={id} className="club-book">
              <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} />
              <span className="club-book__text">
                <span className="club-book__title">{book.title}</span>
                {book.authors && <span className="club-book__detail">{book.authors}</span>}
                {by && <span className="club-book__detail">suggested by {by.id === api.me ? 'you' : by.displayName}</span>}
                <span className="club-actions">
                  {organiser && (
                    <button
                      type="button" disabled={waiting} aria-label={`Start reading ${book.title}`}
                      onClick={() => setOpen({ name: 'start', title: book.title, what: { suggestion: id } })}
                    >
                      Start reading
                    </button>
                  )}
                  {(organiser || by?.id === api.me) && (
                    <button type="button" className="quiet" disabled={waiting} aria-label={`Remove ${book.title}`} onClick={() => void tap(() => clubs.removeSuggestion(id))}>
                      Remove
                    </button>
                  )}
                </span>
              </span>
            </li>
          ))}
        </ul>
      </section>

      {club.earlier.length > 0 && (
        <section aria-labelledby="club-earlier">
          <h2 id="club-earlier">Earlier books</h2>
          <ul className="club-list">
            {club.earlier.map(({ id, book }) => (
              <li key={id} className="club-book">
                <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} />
                <span className="club-book__text">
                  <span className="club-book__title">{book.title}</span>
                  {book.authors && <span className="club-book__detail">{book.authors}</span>}
                </span>
              </li>
            ))}
          </ul>
        </section>
      )}

      <section aria-labelledby="club-members">
        <h2 id="club-members">Members</h2>
        <ul className="person-list">
          {club.members.map((m) => (
            <PersonRow key={m.person.id} person={m.person} detail={!m.joined ? 'Invited' : m.organiser ? 'Organiser' : undefined}>
              {organiser && m.person.id !== api.me && (m.joined ? (
                <button type="button" className="quiet" disabled={waiting} aria-label={`Remove ${m.person.displayName}`} onClick={() => setOpen({ name: 'remove', person: m.person })}>
                  Remove
                </button>
              ) : (
                <button
                  type="button" className="quiet" disabled={waiting} aria-label={`Take back the invitation to ${m.person.displayName}`}
                  onClick={() => void tap(() => clubs.remove(club.id, m.person.id))}
                >
                  Take back
                </button>
              ))}
            </PersonRow>
          ))}
        </ul>
        <div className="club-actions">
          {organiser && <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'invite' })}>Invite friends</button>}
          {organiser && <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'rename' })}>Rename</button>}
          <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'leave' })}>Leave club</button>
          {organiser && <button type="button" className="danger" disabled={waiting} onClick={() => setOpen({ name: 'close' })}>Close club</button>}
        </div>
      </section>

      {open?.name === 'suggest' && (
        <SuggestBook
          store={store}
          lookup={lookup}
          suggest={async (book) => {
            let added = true
            await act(async () => {
              added = await clubs.suggest(club.id, book)
            })
            return added
          }}
          onClose={close}
        />
      )}
      {open?.name === 'choose-start' && (
        <ChooseMine title={current ? 'Start another book' : 'Start a book'} store={store} onPick={(book) => setOpen({ name: 'start', title: book.title, what: { book } })} onClose={close} />
      )}
      {open?.name === 'choose-copy' && current && (
        <ChooseMine
          title="Choose my copy"
          details
          store={store}
          onPick={(_book, id) => {
            close()
            link(() => linkCopy(clubs, store, current, id))
          }}
          onClose={close}
        />
      )}
      {open?.name === 'start' && (
        <StartReading
          title={open.title}
          current={current?.book.title ?? null}
          start={(date) => finish(() => clubs.startBook(club.id, open.what, date))}
          onClose={close}
        />
      )}
      {open?.name === 'date' && current && (
        <FinishDate date={current.finishBy} save={(date) => finish(() => clubs.setFinish(current.id, date))} onClose={close} />
      )}
      {open?.name === 'finish' && current && (
        <ConfirmDialog
          title="Finish reading?" body={finishBookText(current.book.title)} confirm="Finish reading"
          onConfirm={() => finish(() => clubs.finishBook(current.id))} onClose={close}
        />
      )}
      {open?.name === 'invite' && (
        <InviteFriends
          club={club}
          invite={(friends) => finish(async () => {
            toast.show(invitedText(await clubs.invite(club.id, friends), friends.length))
          })}
          onClose={close}
        />
      )}
      {open?.name === 'rename' && <RenameClub name={club.name} save={(name) => finish(() => clubs.rename(club.id, name))} onClose={close} />}
      {open?.name === 'remove' && (
        <ConfirmDialog
          title={`Remove ${open.person.displayName}?`} body={removeText(open.person.displayName)} confirm="Remove" danger
          onConfirm={() => finish(() => clubs.remove(club.id, open.person.id))} onClose={close}
        />
      )}
      {open?.name === 'leave' && (
        <ConfirmDialog title="Leave club?" body={leaveText(club, api.me)} confirm="Leave club" danger onConfirm={() => goAway(() => clubs.leave(club.id))} onClose={close} />
      )}
      {open?.name === 'close' && (
        <ConfirmDialog title="Close club?" body={CLOSE_CLUB} confirm="Close club" danger onConfirm={() => goAway(() => clubs.close(club.id))} onClose={close} />
      )}
    </>
  )
}

function Page({ id, clubs, lookup }: { id: number; clubs: ClubsApi; lookup: Lookup }) {
  const { nav } = useCommunity()
  const store = useStore()
  const toast = useToast()
  const { data, error, kind, loading, reload } = useLoaded(() => openClub(clubs, store, id), `club:${id}`, (e) => clubMessage(e, 'open'))
  const [changed, setChanged] = useState(false)
  // Said once the page shows the club as it is now; a club that is gone says that instead.
  useEffect(() => {
    if (!changed || loading) return
    setChanged(false)
    if (error === null) toast.show(CLUB_CHANGED)
  }, [changed, loading, error, toast])
  const onChanged = () => {
    reload()
    setChanged(true)
  }
  const club = kind === 'not_available' ? null : data
  return (
    <main className="community-page club-page">
      <button type="button" className="back-link" onClick={nav.openFeed}>Back to the community</button>
      {kind === 'not_available' && <p className="empty">{error}</p>}
      {error && kind !== 'not_available' && <LoadError message={error} onRetry={reload} />}
      {!club && loading && <p className="loading-inline">Loading…</p>}
      {club && <View club={club} clubs={clubs} lookup={lookup} reload={reload} onChanged={onChanged} busy={loading} />}
    </main>
  )
}

/** One club: what it reads and how far each member is, its suggestions, its earlier books and its members. */
export function ClubPage({ id, lookup = defaultLookup }: { id: number; lookup?: Lookup }) {
  const { clubs } = useCommunity()
  return <NeedsProfile>{clubs && <Page id={id} clubs={clubs} lookup={lookup} />}</NeedsProfile>
}
