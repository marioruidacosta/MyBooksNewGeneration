import { useState } from 'react'
import { FriendPicker } from '../community/FriendPicker'
import { Dialog, LoadError } from '../community/ui'
import { useFriends } from '../community/useFriends'
import type { ClubsApi } from './api'
import { MAX_CLUB_NAME, MAX_CLUB_PEOPLE } from './model'
import { CLUB_FULL, clubMessage } from './text'
import { useChosen } from './useChosen'

/** A name and, if wanted, the first friends to invite. */
export function StartClub({ clubs, onStarted, onClose }: { clubs: ClubsApi; onStarted: (id: number) => void; onClose: () => void }) {
  const { data: friends, error: friendsError, loading, reload } = useFriends()
  const max = MAX_CLUB_PEOPLE - 1
  const { chosen, toggle } = useChosen(max)
  const [name, setName] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const start = async () => {
    setBusy(true)
    setError(null)
    try {
      onStarted(await clubs.start(name.trim(), [...chosen]))
    } catch (e) {
      setError(clubMessage(e, 'start'))
      setBusy(false)
    }
  }

  return (
    <Dialog title="Start a club" onClose={onClose}>
      <label className="dialog__field">
        Name
        <input value={name} maxLength={MAX_CLUB_NAME} onChange={(e) => setName(e.target.value)} />
      </label>
      {loading && !friends && <p className="loading-inline">Loading friends…</p>}
      {friendsError && !friends && <LoadError message={friendsError} onRetry={reload} />}
      {friends?.length === 0 && <p className="field-hint">Add friends in Community to invite them.</p>}
      {friends && friends.length > 0 && (
        <>
          <p className="club-invite">Invite friends (optional)</p>
          <FriendPicker friends={friends} chosen={chosen} onToggle={toggle} max={max} />
          {chosen.size >= max && <p className="field-hint">{CLUB_FULL}</p>}
        </>
      )}
      {error && <p className="error" role="alert">{error}</p>}
      <div className="dialog__actions">
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy || name.trim() === ''} onClick={() => void start()}>
          {busy ? 'Starting…' : 'Start club'}
        </button>
      </div>
    </Dialog>
  )
}
