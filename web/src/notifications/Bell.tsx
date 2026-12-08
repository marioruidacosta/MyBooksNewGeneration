import { useCallback, useEffect, useState } from 'react'
import { Dialog } from '../community/ui'
import { browserStorage, loadState, markRead, refreshNotices, type NoticeStorage } from './noticeCenter'
import type { Notice, NoticeInputs, NoticeTarget } from './notices'

/** How often the open tab looks again. */
const EVERY = 15 * 60_000

type Props = {
  source: (now: number) => Promise<NoticeInputs>
  onOpen: (target: NoticeTarget) => void
  onFavouriteAuthors: () => void
  storage?: NoticeStorage
}

/** The bell beside search: unread count as its badge; opening the list marks it all read. */
export function Bell({ source, onOpen, onFavouriteAuthors, storage = browserStorage }: Props) {
  const [notices, setNotices] = useState<Notice[]>([])
  const [read, setRead] = useState(() => new Set(loadState(storage).read))
  // What was unread when the list opened (bold); null while it is closed.
  const [bold, setBold] = useState<Set<string> | null>(null)

  const refresh = useCallback(async () => {
    const now = Date.now()
    const inputs = await source(now)
    setNotices(refreshNotices(inputs, storage, now))
    setRead(new Set(loadState(storage).read))
  }, [source, storage])

  useEffect(() => {
    void refresh()
    const onShow = () => {
      if (document.visibilityState === 'visible') void refresh()
    }
    document.addEventListener('visibilitychange', onShow)
    const timer = setInterval(() => void refresh(), EVERY)
    return () => {
      document.removeEventListener('visibilitychange', onShow)
      clearInterval(timer)
    }
  }, [refresh])

  const unread = notices.filter((n) => !read.has(n.id)).map((n) => n.id)
  const open = () => {
    markRead(storage, unread)
    setRead(new Set([...read, ...unread]))
    setBold(new Set(unread))
  }
  const go = (act: () => void) => {
    setBold(null)
    act()
  }

  return (
    <>
      <button type="button" className="bell" aria-label={unread.length > 0 ? `Notifications, ${String(unread.length)} new` : 'Notifications'} onClick={open}>
        <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
          <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
        </svg>
        {unread.length > 0 && <span className="nav-badge" aria-hidden="true">{unread.length > 9 ? '9+' : unread.length}</span>}
      </button>
      {bold && (
        <Dialog title="Notifications" onClose={() => setBold(null)}>
          {notices.length === 0 ? <p className="hint">Nothing new</p> : (
            <ul className="notices">
              {notices.map((n) => (
                <li key={n.id}>
                  <button type="button" className={bold.has(n.id) ? 'notice notice--unread' : 'notice'} onClick={() => go(() => onOpen(n.target))}>
                    {n.text}
                  </button>
                </li>
              ))}
            </ul>
          )}
          <button type="button" className="quiet" onClick={() => go(onFavouriteAuthors)}>Favourite authors</button>
        </Dialog>
      )}
    </>
  )
}
