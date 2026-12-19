import { useContext, useEffect, useId, useRef, useState, type KeyboardEvent as ReactKeyboardEvent, type ReactNode } from 'react'
import { Link, useLocation } from '@tanstack/react-router'
import { SuggestionBadge } from '../community/SuggestionBadge'
import { useOptionalCommunity } from '../community/useCommunity'
import { AccountEmailContext } from './account'
import { ThemeSwitch } from '../ThemeSwitch'

const svg = (children: ReactNode) => (
  <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
    {children}
  </svg>
)

const icons = {
  library: svg(
    <>
      <path d="M5 4v16" />
      <path d="M10 4v16" />
      <path d="m14.5 5.5 4 14" />
      <path d="M3 20h18" />
    </>,
  ),
  add: svg(
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 8v8M8 12h8" />
    </>,
  ),
  community: svg(
    <>
      <circle cx="9" cy="8" r="3.25" />
      <path d="M3 19.5c.6-3.6 3-5.5 6-5.5s5.4 1.9 6 5.5" />
      <path d="M16 5.2a3.25 3.25 0 0 1 0 5.6" />
      <path d="M17.5 14.4c1.9.7 3.1 2.4 3.5 5.1" />
    </>,
  ),
  // A seal with "!", as Android's New books tab.
  newBooks: svg(
    <>
      <path d="m12 2.8 2.3 1.7 2.8-.2.9 2.7 2.3 1.6-.9 2.7.9 2.7-2.3 1.6-.9 2.7-2.8-.2-2.3 1.7-2.3-1.7-2.8.2-.9-2.7-2.3-1.6.9-2.7-.9-2.7 2.3-1.6.9-2.7 2.8.2Z" />
      <path d="M12 8v4.5M12 15.6v.1" />
    </>,
  ),
  more: svg(
    <>
      <circle cx="5.5" cy="12" r="1.25" />
      <circle cx="12" cy="12" r="1.25" />
      <circle cx="18.5" cy="12" r="1.25" />
    </>,
  ),
}

/** The pages under More: the bar holds the four used most. */
const MORE_PATHS = ['/physical', '/news', '/import', '/tidy', '/quotes']

/**
 * The phone's main navigation, fixed at the bottom where a thumb reaches (the installed app has no browser Back button):
 * Library, Add, New books (New in Portugal), Community, and More for the physical library, news, the year, Quotes, Import,
 * Tidy up, the theme and signing out. Challenges are reached from the Library's reading activity.
 */
export function BottomBar({ onSignOut }: { onSignOut: () => void }) {
  const [open, setOpen] = useState(false)
  const pathname = useLocation({ select: (l) => l.pathname })
  const sheetId = useId()
  const moreRef = useRef<HTMLButtonElement>(null)
  const sheetRef = useRef<HTMLDivElement>(null)
  /** A page was chosen from the sheet: once it shows, its heading takes the focus (the link that had it is gone). */
  const headingNext = useRef(false)
  const holdsCurrentPage = MORE_PATHS.some((p) => pathname === p || pathname.startsWith(`${p}/`))

  // A page was chosen (here or anywhere): the sheet is done.
  useEffect(() => {
    setOpen(false)
    if (!headingNext.current) return
    headingNext.current = false
    // The page may still be loading: look for its heading for a moment.
    let tries = 0
    const timer = setInterval(() => {
      const heading = document.querySelector<HTMLElement>('main h1, h1')
      if (heading) {
        if (!heading.hasAttribute('tabindex')) heading.tabIndex = -1
        heading.focus()
      }
      if (heading || ++tries > 40) clearInterval(timer)
    }, 50)
    return () => clearInterval(timer)
  }, [pathname])

  // The sheet takes the focus when it opens.
  useEffect(() => {
    if (open) sheetRef.current?.querySelector<HTMLElement>('a, button, select')?.focus()
  }, [open])

  const closeToMore = () => {
    setOpen(false)
    moreRef.current?.focus()
  }

  /** A link in the sheet was chosen: another page puts focus on its heading; the same page gives it back to More. */
  const choose = (to: string) => {
    if (pathname === to) closeToMore()
    else {
      headingNext.current = true
      setOpen(false)
    }
  }

  /** Tab goes round inside the sheet, which is modal in effect: the page behind is dimmed. */
  const keepTabInside = (e: ReactKeyboardEvent<HTMLDivElement>) => {
    if (e.key !== 'Tab') return
    const items = [...e.currentTarget.querySelectorAll<HTMLElement>('a, button, select')]
    if (items.length === 0) return
    const first = items[0]
    const last = items[items.length - 1]
    if (e.shiftKey && document.activeElement === first) {
      e.preventDefault()
      last.focus()
    } else if (!e.shiftKey && document.activeElement === last) {
      e.preventDefault()
      first.focus()
    }
  }

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      setOpen(false)
      moreRef.current?.focus()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [open])

  return (
    <>
      {open && (
        <div className="more-backdrop" onClick={closeToMore}>
          <div
            id={sheetId}
            ref={sheetRef}
            className="more-sheet"
            role="dialog"
            aria-label="More"
            onClick={(e) => e.stopPropagation()}
            onKeyDown={keepTabInside}
          >
            <MoreSheetWho />
            <Link to="/physical" onClick={() => choose('/physical')}>
              Physical library
            </Link>
            <Link to="/news" onClick={() => choose('/news')}>
              Book news
            </Link>
            <Link to="/quotes" onClick={() => choose('/quotes')}>
              Quotes
            </Link>
            <Link to="/import" onClick={() => choose('/import')}>
              Import
            </Link>
            <Link to="/tidy" onClick={() => choose('/tidy')}>
              Tidy up
            </Link>
            <div className="more-sheet__row">
              <span>Theme</span>
              <ThemeSwitch />
            </div>
            <button type="button" className="quiet" onClick={onSignOut}>
              Sign out
            </button>
          </div>
        </div>
      )}
      <nav className="bottom-bar" aria-label="Main">
        <Link to="/" activeOptions={{ exact: true }}>
          {icons.library}
          <span>Library</span>
        </Link>
        <Link to="/add">
          {icons.add}
          <span>Add</span>
        </Link>
        <Link to="/releases">
          {icons.newBooks}
          <span>New books</span>
        </Link>
        <Link to="/community">
          {icons.community}
          <span>Community</span>
          <SuggestionBadge />
        </Link>
        <button
          ref={moreRef}
          type="button"
          className="bottom-bar__more"
          aria-expanded={open}
          aria-controls={open ? sheetId : undefined}
          data-current={holdsCurrentPage ? 'true' : undefined}
          onClick={() => setOpen((o) => !o)}
        >
          {icons.more}
          <span>More</span>
        </button>
      </nav>
    </>
  )
}

/** The More sheet's top: who is signed in, as the top bar's picture says. */
function MoreSheetWho() {
  const profile = useOptionalCommunity()?.profile
  const email = useContext(AccountEmailContext)
  if (!profile && !email) return null
  return (
    <p className="more-sheet__who">
      {profile ? <><strong>{profile.displayName}</strong> <span>@{profile.username}</span></> : <span>{email}</span>}
    </p>
  )
}
