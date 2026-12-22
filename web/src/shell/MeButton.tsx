import { useContext, useEffect, useId, useRef, useState } from 'react'
import { Avatar } from '../community/ui'
import { useOptionalCommunity } from '../community/useCommunity'
import { ThemeSwitch } from '../ThemeSwitch'
import { AccountEmailContext, initials } from './account'

/**
 * Who is signed in, at the right end of the top bar: their picture (or initials), and on a wide screen their @username.
 * It opens a small card with the name, the @username (or the email, before a username is chosen), on a wide screen the
 * theme, then Account and Sign out.
 */
export function MeButton({ onSignOut, wide = false }: { onSignOut: () => void; wide?: boolean }) {
  const community = useOptionalCommunity()
  const email = useContext(AccountEmailContext) ?? ''
  const profile = community?.profile ?? null
  const [open, setOpen] = useState(false)
  const cardId = useId()
  const buttonRef = useRef<HTMLButtonElement>(null)
  const boxRef = useRef<HTMLDivElement>(null)
  const handle = profile ? `@${profile.username}` : email
  const name = profile?.displayName || email
  const person = { displayName: name, avatarUrl: profile?.avatarUrl ?? null }
  const letters = initials(profile?.displayName, email)

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      setOpen(false)
      buttonRef.current?.focus()
    }
    const onDown = (e: PointerEvent) => {
      if (!boxRef.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('keydown', onKey)
    document.addEventListener('pointerdown', onDown)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('pointerdown', onDown)
    }
  }, [open])

  return (
    <div className="me" ref={boxRef}>
      <button
        ref={buttonRef}
        type="button"
        className="me__button"
        aria-label={`Your account: ${handle}`}
        aria-expanded={open}
        aria-controls={open ? cardId : undefined}
        onClick={() => setOpen((o) => !o)}
      >
        <Avatar person={person} size={wide ? 36 : 32} letters={letters} />
        {wide && profile && <span className="me__handle">{handle}</span>}
      </button>
      {open && (
        <div id={cardId} className="me__card" role="dialog" aria-label="Your account">
          <div className="me__who">
            <Avatar person={person} size={48} letters={letters} />
            <div className="me__names">
              {profile && <strong>{profile.displayName}</strong>}
              <span>{handle}</span>
            </div>
          </div>
          {/* A computer's top bar has no room for it; the phone keeps it under More. */}
          {wide && (
            <label className="me__theme">
              <span>Theme</span>
              <ThemeSwitch />
            </label>
          )}
          {community && (
            <button type="button" className="quiet" onClick={() => { setOpen(false); community.nav.openAccount() }}>
              Account
            </button>
          )}
          <button type="button" className="quiet" onClick={() => { setOpen(false); onSignOut() }}>
            Sign out
          </button>
        </div>
      )}
    </div>
  )
}
