import { useContext, useState, type ReactNode } from 'react'
import { OwlsHidden } from '../brand/owlsHidden'
import { useToast } from '../ui/toastContext'
import { CommunityError, communityMessage } from './api'
import { JoinCommunity } from './JoinCommunity'
import { useCommunity } from './useCommunity'
import { Avatar, Dialog } from './ui'
import { useLoaded } from './useLoaded'

/**
 * An opened invitation link: who it is from, and whether to be friends. [onClose] leaves it. Someone who isn't in the
 * community yet chooses a name first, on a page of its own: [onJoining] tells when.
 */
export function InviteDialog({ code, onClose, onJoining }: { code: string; onClose: () => void; onJoining?: (joining: boolean) => void }) {
  const { api, nav } = useCommunity()
  const toast = useToast()
  const opening = useContext(OwlsHidden)
  const { data: from, error: loadError, loading, reload } = useLoaded(() => api.invitation(code), code)
  const [step, setStep] = useState<'ask' | 'join' | 'ended'>('ask')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  // Under the opening quote, the key that leaves the quote would answer the question too.
  if (opening || (loading && !from)) return null

  const accept = async (name: string) => {
    setBusy(true)
    setError(null)
    try {
      const id = await api.acceptInvitation(code)
      toast.show(`You and ${name} are now friends`)
      nav.openPerson(id)
    } catch (e) {
      const kind = e instanceof CommunityError ? e.kind : 'other'
      setStep(kind === 'no_profile' ? 'join' : kind === 'not_available' ? 'ended' : 'ask')
      onJoining?.(kind === 'no_profile')
      setError(communityMessage(e))
      setBusy(false)
    }
  }

  const only = (title: string, body: ReactNode) => (
    <Dialog title={title} onClose={onClose}>
      <p>{body}</p>
      <div className="dialog__actions"><button type="button" className="primary" onClick={onClose}>OK</button></div>
    </Dialog>
  )

  if (loadError) {
    return (
      <Dialog title="The invitation couldn't be opened" onClose={onClose}>
        <p>{loadError}</p>
        <div className="dialog__actions">
          <button type="button" className="quiet" onClick={onClose}>Not now</button>
          <button type="button" className="primary" onClick={reload}>Try again</button>
        </div>
      </Dialog>
    )
  }
  if (!from || step === 'ended') {
    return only('This link no longer works', 'An invitation works for 30 days, and a new link turns the old one off. Ask your friend for a new one.')
  }
  const name = from.displayName
  if (from.state === 'mine') return only('This is your own link', 'Send it to a friend. Whoever opens it and accepts becomes your friend here.')
  if (from.state === 'friends') return only(`You and ${name} are already friends`, 'You see each other in Community.')
  if (step === 'join') {
    return <JoinCommunity lead={`Choose the name ${name} will see. Then you're friends.`} onJoined={() => void accept(name)} />
  }
  return (
    <Dialog
      title={`${name} invited you. Be friends?`}
      onClose={onClose}
      head={(heading) => <div className="invite-ask"><Avatar person={from} size={64} />{heading}</div>}
    >
      <p className="invite-ask__body">You will see each other's reading, as far as each of you shares it.</p>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="dialog__actions invite-ask__actions">
        <button type="button" onClick={onClose}>Not now</button>
        <button type="button" className="primary" disabled={busy} onClick={() => void accept(name)}>Be friends</button>
      </div>
    </Dialog>
  )
}
