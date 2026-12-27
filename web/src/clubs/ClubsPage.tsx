import { useContext, useEffect, useState, type CSSProperties } from 'react'
import { NeedsProfile } from '../community/CommunityPage'
import { CommunityCover, LoadError } from '../community/ui'
import { useCommunity } from '../community/useCommunity'
import { useLoaded } from '../community/useLoaded'
import { SharingContext } from '../share/SharingContext'
import { useStore } from '../sync/StoreContext'
import type { ClubsApi } from './api'
import { Face, Faces, Icon } from './ClubUi'
import type { ClubInvitation, CoverBook } from './model'
import { notIn, tidyCovers } from './privateCovers'
import { StartClub } from './StartClub'
import { booksText, clubMessage, invitationNote, invitationText, membersText, NO_CLUBS } from './text'

function Invitation({ clubs, invitation, onAnswered }: { clubs: ClubsApi; invitation: ClubInvitation; onAnswered: () => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const answer = async (join: boolean) => {
    setBusy(true)
    setError(null)
    try {
      await clubs.answer(invitation.id, join)
      onAnswered()
    } catch (e) {
      setError(clubMessage(e, 'join'))
      setBusy(false)
    }
  }
  return (
    <li className="club-row club-row--invitation">
      {invitation.by && <Face person={invitation.by} size={40} />}
      <div className="club-row__text">
        <p className="club-row__who">{invitationText(invitation)}</p>
        <p className="club-soft">{invitationNote(invitation)}</p>
        {error && <p className="error" role="alert">{error}</p>}
        <span className="club-pair">
          <button type="button" className="primary" disabled={busy} aria-label={`Join ${invitation.name}`} onClick={() => void answer(true)}>Join</button>
          <button type="button" disabled={busy} aria-label={`No thanks to ${invitation.name}`} onClick={() => void answer(false)}>No thanks</button>
        </span>
      </div>
    </li>
  )
}

const MAX_FANNED = 3

/** The covers of the books a club is reading, the first in front; a question mark when there is none. */
function Fan({ books }: { books: CoverBook[] }) {
  if (books.length === 0) return <span className="club-fan club-fan--none" aria-hidden="true">?</span>
  const fanned = books.slice(0, MAX_FANNED)
  return (
    <span className="club-fan" style={{ '--books': fanned.length } as CSSProperties} aria-hidden="true">
      {fanned.map((b, i) => <CommunityCover key={`${b.title}:${i}`} title={b.title} authors={b.authors} url={b.coverUrl} className={`club-cover club-cover--small club-fan__${i}`} />)}
    </span>
  )
}

function Clubs({ clubs }: { clubs: ClubsApi }) {
  const { nav } = useCommunity()
  const { data, error, loading, reload } = useLoaded(() => clubs.mine(), 'clubs', (e) => clubMessage(e, 'open'))
  const store = useStore()
  const publisher = useContext(SharingContext)
  useEffect(() => {
    if (data && !loading && publisher) void tidyCovers(store, publisher, notIn(data.clubs))
  }, [data, loading, publisher, store])
  const [starting, setStarting] = useState(false)
  const start = <button type="button" onClick={() => setStarting(true)}>Start a club</button>
  const none = data !== null && data.clubs.length === 0
  return (
    <main className="community-page">
      <div className="club-top">
        <button type="button" className="club-back" onClick={nav.openFeed}><Icon name="back" />Community</button>
      </div>
      <div className="clubs__head">
        <h1>Book clubs</h1>
        {data && !none && start}
      </div>
      {error && <LoadError message={error} onRetry={reload} />}
      {!data && loading && <p className="loading-inline">Loading…</p>}
      {none && data.invitations.length === 0 && <p className="community-note">{NO_CLUBS}</p>}
      {data && data.invitations.length > 0 && (
        <ul className="club-list">
          {data.invitations.map((i) => <Invitation key={i.id} clubs={clubs} invitation={i} onAnswered={reload} />)}
        </ul>
      )}
      {data && !none && (
        <ul className="club-list">
          {data.clubs.map((c) => (
            <li key={c.id}>
              <button type="button" className="club-row" onClick={() => nav.openClub(c.id)}>
                <Fan books={c.books} />
                <span className="club-row__text">
                  <span className="club-row__name">{c.name}</span>
                  <span className={c.books.length === 0 ? 'club-row__books club-soft' : 'club-row__books'}>{booksText(c.books.map((b) => b.title))}</span>
                  <span className="club-people"><Faces people={c.people} />{membersText(c.members)}</span>
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {none && start}
      {starting && <StartClub clubs={clubs} onStarted={nav.openClub} onClose={() => setStarting(false)} />}
    </main>
  )
}

/** The Book clubs page, from Community: my clubs, invitations, and a way to start one. */
export function ClubsPage() {
  const { clubs } = useCommunity()
  return <NeedsProfile>{clubs && <Clubs clubs={clubs} />}</NeedsProfile>
}
