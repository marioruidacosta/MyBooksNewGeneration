import { useState } from 'react'
import { useToast } from '../ui/toastContext'
import { INVITE_TEXT, dayAndMonth, inviteUrl } from './invite'
import { useCommunity } from './useCommunity'
import { ConfirmDialog, LoadError } from './ui'
import { useLoaded } from './useLoaded'

/** My invitation link: to share, to copy, and to replace by a new one. */
export function InviteCard() {
  const { api } = useCommunity()
  const toast = useToast()
  const link = useLoaded(() => api.inviteLink(), 'invite-link')
  const [renewing, setRenewing] = useState(false)
  const url = link.data && inviteUrl(link.data.code)

  const copy = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text)
      toast.show('Link copied')
    } catch {
      toast.show("Couldn't copy the link. Try again.")
    }
  }
  const share = async (to: string) => {
    if (typeof navigator.share !== 'function') return copy(`${INVITE_TEXT} ${to}`)
    try {
      await navigator.share({ text: INVITE_TEXT, url: to })
    } catch (e) {
      // Closed without sharing.
      if (e instanceof DOMException && e.name === 'AbortError') return
      await copy(`${INVITE_TEXT} ${to}`)
    }
  }

  return (
    <section className="invite-card" aria-labelledby="invite-title">
      <h2 id="invite-title">Invite a friend</h2>
      <p>Whoever opens your link and accepts becomes your friend here.</p>
      {link.error && !link.data ? (
        <LoadError message={link.error} onRetry={link.reload} />
      ) : (
        <>
          <div className="invite-card__link">
            <span>{link.data ? `…/invite/${link.data.code}` : 'Making your link…'}</span>
            <button type="button" className="quiet" aria-label="Copy the link" disabled={!url} onClick={() => url && void copy(url)}>Copy</button>
          </div>
          <button type="button" className="primary" disabled={!url} onClick={() => url && void share(url)}>Share the link</button>
          <p className="invite-card__until">
            {link.data ? `Works until ${dayAndMonth(link.data.expiresAt)}.` : 'Works for 30 days.'}{' '}
            <button type="button" className="quiet" disabled={!url} onClick={() => setRenewing(true)}>Make a new link</button>
          </p>
        </>
      )}
      {renewing && (
        <ConfirmDialog
          title="Make a new link?"
          body="The one you sent before stops working."
          confirm="Make a new link"
          onConfirm={async () => {
            const fresh = await api.inviteLink(true)
            link.setData(() => fresh)
          }}
          onClose={() => setRenewing(false)}
        />
      )}
    </section>
  )
}
