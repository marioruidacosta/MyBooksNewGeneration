import { useContext, useEffect, useState, type ReactNode } from 'react'
import { defaultLookup, type Lookup } from '../add/lookup'
import { CommunityError } from '../community/api'
import { NeedsProfile } from '../community/CommunityPage'
import type { FeedBook, Person } from '../community/model'
import { currentOccasion } from '../brand/occasion'
import { OwlPicture } from '../brand/OwlPicture'
import { CommunityCover, ConfirmDialog, LoadError, PersonLink } from '../community/ui'
import { useCommunity } from '../community/useCommunity'
import { useLoaded } from '../community/useLoaded'
import { SharingContext } from '../share/SharingContext'
import { useStore } from '../sync/StoreContext'
import { useToast } from '../ui/toastContext'
import type { ClubsApi } from './api'
import { ChooseMine, EditReading, InviteFriends, RenameClub, StartReading, SuggestBook } from './ClubDialogs'
import { Face, Faces, Icon, MoreMenu, Section, type MenuItem } from './ClubUi'
import { MAX_CLUB_READINGS, type Club, type Reading } from './model'
import { addForClub, linkCopy, openClub } from './openClub'
import { ReadingCard } from './ReadingCard'
import {
  CLOSE_CLUB, CLUB_CHANGED, clubMessage, FINISH_READING, firstBookText, FIVE_BOOKS, invitedText, leaveText, membersText, monthText, PROGRESS_SEEN, READ_LATER, removeText,
} from './text'

type Start = { suggestion: number } | { book: FeedBook }
type Open =
  | { name: 'suggest' | 'choose-start' | 'invite' | 'rename' | 'leave' | 'close' }
  | { name: 'choose-copy' | 'edit' | 'finish' | 'later'; reading: Reading }
  /** [mine]: its id in my library, when it was chosen there. */
  | { name: 'start'; book: FeedBook; what: Start; mine?: string }
  | { name: 'remove'; person: Person }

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
  const publisher = useContext(SharingContext)
  const [open, setOpen] = useState<Open | null>(null)
  const [acting, setActing] = useState(false)
  /** Said until the page shows the club again. */
  const [copyProblem, setCopyProblem] = useState<{ club: Club; reading: number; text: string } | null>(null)
  const { readings, organiser } = club
  const joined = club.members.filter((m) => m.joined)
  const close = () => setOpen(null)
  const waiting = busy || acting
  const full = readings.length >= MAX_CLUB_READINGS
  const [question, answer] = firstBookText(club)

  /** [book] as members get it: a cover photo of my library ([id] is its id there) goes as its shared copy, or not at all. */
  const toShare = async (book: FeedBook, id: string | null | undefined): Promise<FeedBook> =>
    id && book.coverUrl === null && publisher ? { ...book, coverUrl: await publisher.reviewPhotoCopy(id) } : book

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
  const link = (reading: Reading, run: () => Promise<void>) => {
    setCopyProblem(null)
    void tap(run, (e) => setCopyProblem({ club, reading: reading.id, text: clubMessage(e, 'link') }))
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
    nav.openClubs()
  }

  const menu: MenuItem[] = [
    ...(organiser ? [{ label: 'Rename club', onClick: () => setOpen({ name: 'rename' }) }] : []),
    { label: 'Leave club', onClick: () => setOpen({ name: 'leave' }) },
    ...(organiser ? [{ label: 'Close club', danger: true, onClick: () => setOpen({ name: 'close' }) }] : []),
  ]

  return (
    <>
      <TopBar><MoreMenu label="Club options" items={menu} disabled={waiting} /></TopBar>
      <div className="club-head">
        <h1>{club.name}</h1>
        <p className="club-people"><Faces people={joined.map((m) => m.person)} />{membersText(joined.length)}</p>
      </div>

      {readings.length > 0 ? (
        <Section name="readings" title="Reading now">
          <p className="club-soft">{PROGRESS_SEEN}</p>
          {readings.map((r) => (
            <ReadingCard
              key={r.id} reading={r} members={joined} me={api.me} alone={readings.length === 1} waiting={waiting}
              copyTitle={store.books().find((b) => b.id === r.copy)?.title}
              problem={copyProblem?.club === club && copyProblem.reading === r.id ? copyProblem.text : null}
              onEdit={organiser ? () => setOpen({ name: 'edit', reading: r }) : null}
              onAdd={() => link(r, () => addForClub(clubs, store, r))}
              onChooseCopy={() => setOpen({ name: 'choose-copy', reading: r })}
              onShow={(show) => void tap(() => clubs.showProgress(r.id, show))}
            />
          ))}
          <div className={organiser ? 'club-pair club-next' : 'club-next'}>
            {organiser && <button type="button" disabled={waiting || full} onClick={() => setOpen({ name: 'choose-start' })}><Icon name="book" />Start another book</button>}
            <button type="button" disabled={waiting} onClick={() => setOpen({ name: 'suggest' })}><Icon name="plus" />Suggest a book</button>
          </div>
          {organiser && full && <p className="club-soft club-next__full">{FIVE_BOOKS}</p>}
        </Section>
      ) : (
        <section className="club-card club-empty">
          <OwlPicture kind="reading" occasion={currentOccasion()} size={112} />
          <h2>{question}</h2>
          <p className="club-soft">{answer}</p>
          {organiser && <button type="button" className="primary" disabled={waiting} onClick={() => setOpen({ name: 'choose-start' })}>Start a book</button>}
          <button type="button" className={organiser ? undefined : 'primary'} disabled={waiting} onClick={() => setOpen({ name: 'suggest' })}>Suggest a book</button>
        </section>
      )}

      {club.suggestions.length > 0 && (
        <Section name="suggestions" title="Suggested books">
          <ul className="club-list">
            {club.suggestions.map(({ id, book, by }) => (
              <li key={id} className="club-suggestion">
                <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} className="club-cover club-cover--small" />
                <div className="club-suggestion__text">
                  <h3>{book.title}</h3>
                  {book.authors && <p className="club-soft">{book.authors}</p>}
                  {by && <p className="club-soft club-suggestion__by"><Face person={by} size={20} /><span>Suggested by {by.id === api.me ? 'you' : by.displayName}</span></p>}
                  {organiser && (
                    <button
                      type="button" disabled={waiting || full} aria-label={`Start reading ${book.title}`}
                      onClick={() => setOpen({ name: 'start', book, what: { suggestion: id } })}
                    >
                      Start reading
                    </button>
                  )}
                </div>
                {(organiser || by?.id === api.me) && (
                  <button type="button" className="club-icon-button" disabled={waiting} aria-label={`Remove ${book.title}`} onClick={() => void tap(() => clubs.removeSuggestion(id))}>
                    <Icon name="close" />
                  </button>
                )}
              </li>
            ))}
          </ul>
        </Section>
      )}

      {club.earlier.length > 0 && (
        <Section name="earlier" title="Read together">
          <ul className="club-shelf">
            {club.earlier.map(({ id, book, endedAt }) => (
              <li key={id}>
                <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} className="club-cover club-cover--shelf" />
                <span className="club-soft">{monthText(endedAt)}</span>
              </li>
            ))}
          </ul>
        </Section>
      )}

      <Section name="members" title="Members">
        <ul className="club-members">
          {club.members.map((m) => (
            <li key={m.person.id} className={m.joined ? undefined : 'club-members__invited'}>
              <Face person={m.person} size={38} />
              <span className="club-members__text">
                <PersonLink person={m.person} />
                <span className="club-soft">{!m.joined ? 'Invited' : m.organiser ? 'Organiser' : `@${m.person.username}`}</span>
              </span>
              {organiser && m.person.id !== api.me && (
                <MoreMenu
                  label={`Options for ${m.person.displayName}`} disabled={waiting}
                  items={[m.joined
                    ? { label: 'Remove from club', danger: true, onClick: () => setOpen({ name: 'remove', person: m.person }) }
                    : { label: 'Take back invitation', onClick: () => void tap(() => clubs.remove(club.id, m.person.id)) }]}
                />
              )}
            </li>
          ))}
        </ul>
        {organiser && <button type="button" className="club-invite" disabled={waiting} onClick={() => setOpen({ name: 'invite' })}><span><Icon name="plus" /></span>Invite friends</button>}
      </Section>

      {open?.name === 'suggest' && (
        <SuggestBook
          store={store}
          lookup={lookup}
          suggest={async (book, id) => {
            let added = true
            await act(async () => {
              added = await clubs.suggest(club.id, await toShare(book, id))
            })
            return added
          }}
          onClose={close}
        />
      )}
      {open?.name === 'choose-start' && (
        <ChooseMine
          title={readings.length === 0 ? 'Start a book' : 'Start another book'} store={store}
          onPick={(book, mine) => setOpen({ name: 'start', book, what: { book }, mine })} onClose={close}
        />
      )}
      {open?.name === 'choose-copy' && (
        <ChooseMine
          title="Choose my copy"
          details
          store={store}
          onPick={(_book, id) => {
            close()
            link(open.reading, () => linkCopy(clubs, store, open.reading, id))
          }}
          onClose={close}
        />
      )}
      {open?.name === 'start' && (
        <StartReading
          book={open.book} mine={store.books().find((b) => b.id === open.mine)} others={readings} onClose={close}
          start={async (day) => {
            let started = 0
            const done = await act(async () => {
              const what = 'book' in open.what ? { book: await toShare(open.what.book, open.mine) } : open.what
              started = await clubs.startBook(club.id, what, day)
            })
            // The server leaves a book being read as it is, and answers with its reading.
            if (readings.some((r) => r.id === started)) return false
            if (done) close()
            return true
          }}
        />
      )}
      {open?.name === 'edit' && (
        <EditReading
          reading={open.reading} members={joined.length}
          save={(day) => finish(() => clubs.setFinish(open.reading.id, day))}
          onFinish={() => setOpen({ name: 'finish', reading: open.reading })}
          onLater={() => setOpen({ name: 'later', reading: open.reading })}
          onClose={close}
        />
      )}
      {open?.name === 'finish' && (
        <ConfirmDialog
          sheet title={`Finish reading ${open.reading.book.title}?`} body={FINISH_READING} confirm="Finish reading"
          onConfirm={() => finish(() => clubs.finishBook(open.reading.id))} onClose={close}
        />
      )}
      {open?.name === 'later' && (
        <ConfirmDialog
          sheet title={`Read ${open.reading.book.title} later?`} body={READ_LATER} confirm="Read it later"
          onConfirm={() => finish(() => clubs.readLater(open.reading.id))} onClose={close}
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
          sheet title={`Remove ${open.person.displayName}?`} body={removeText(open.person.displayName)} confirm="Remove" danger
          onConfirm={() => finish(() => clubs.remove(club.id, open.person.id))} onClose={close}
        />
      )}
      {open?.name === 'leave' && (
        <ConfirmDialog sheet title="Leave club?" body={leaveText(club, api.me)} confirm="Leave club" danger onConfirm={() => goAway(() => clubs.leave(club.id))} onClose={close} />
      )}
      {open?.name === 'close' && (
        <ConfirmDialog sheet title="Close club?" body={CLOSE_CLUB} confirm="Close club" danger onConfirm={() => goAway(() => clubs.close(club.id))} onClose={close} />
      )}
    </>
  )
}

/** The way back, and what stands at the other end. */
function TopBar({ children }: { children?: ReactNode }) {
  const { nav } = useCommunity()
  return (
    <div className="club-top">
      <button type="button" className="club-icon-button" aria-label="Back to Book clubs" onClick={nav.openClubs}><Icon name="back" /></button>
      {children}
    </div>
  )
}

function Page({ id, clubs, lookup }: { id: number; clubs: ClubsApi; lookup: Lookup }) {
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
      {!club && <TopBar />}
      {kind === 'not_available' && <p className="empty">{error}</p>}
      {error && kind !== 'not_available' && <LoadError message={error} onRetry={reload} />}
      {!club && loading && <p className="loading-inline">Loading…</p>}
      {club && <View club={club} clubs={clubs} lookup={lookup} reload={reload} onChanged={onChanged} busy={loading} />}
    </main>
  )
}

/** One club: the books it reads and how far each member is, its suggestions, what it has read and its members. */
export function ClubPage({ id, lookup = defaultLookup }: { id: number; lookup?: Lookup }) {
  const { clubs } = useCommunity()
  return <NeedsProfile>{clubs && <Page id={id} clubs={clubs} lookup={lookup} />}</NeedsProfile>
}
