import { useState } from 'react'
import { LoadError } from '../community/ui'
import { useCommunity } from '../community/useCommunity'
import { useLoaded } from '../community/useLoaded'
import type { ClubsApi } from './api'
import type { ClubInvitation } from './model'
import { StartClub } from './StartClub'
import { clubMessage, INVITATION_NOTE, invitationText, membersText, NO_CLUBS, rowText } from './text'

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
    <li className="club-invitation">
      <p className="club-invitation__who">{invitationText(invitation)}</p>
      <p className="club-invitation__note">{INVITATION_NOTE}</p>
      {error && <p className="error" role="alert">{error}</p>}
      <span className="club-invitation__actions">
        <button type="button" className="primary" disabled={busy} aria-label={`Join ${invitation.name}`} onClick={() => void answer(true)}>Join</button>
        <button type="button" className="quiet" disabled={busy} aria-label={`No thanks to ${invitation.name}`} onClick={() => void answer(false)}>No thanks</button>
      </span>
    </li>
  )
}

function Clubs({ clubs }: { clubs: ClubsApi }) {
  const { nav } = useCommunity()
  const { data, error, reload } = useLoaded(() => clubs.mine(), 'clubs', (e) => clubMessage(e, 'open'))
  const [starting, setStarting] = useState(false)
  const start = <button type="button" onClick={() => setStarting(true)}>Start a club</button>
  const none = data !== null && data.clubs.length === 0
  return (
    <section className="clubs" aria-labelledby="clubs-title">
      <div className="clubs__head">
        <h2 id="clubs-title">Book clubs</h2>
        {data && !none && start}
      </div>
      {error && <LoadError message={error} onRetry={reload} />}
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
                <span className="club-row__name">{c.name}</span>
                <span className="club-row__book">{rowText(c)}</span>
                <span className="club-row__members">{membersText(c.members)}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {none && start}
      {starting && <StartClub clubs={clubs} onStarted={nav.openClub} onClose={() => setStarting(false)} />}
    </section>
  )
}

/** "Book clubs" on Community's Friends tab: my clubs, invitations, and a way to start one. */
export function ClubsSection() {
  const { clubs } = useCommunity()
  return clubs && <Clubs clubs={clubs} />
}
