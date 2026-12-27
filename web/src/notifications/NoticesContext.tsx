import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { browserStorage, loadState, markRead, refreshNotices, remindLater, type NoticeStorage } from './noticeCenter'
import type { Notice, NoticeInputs } from './notices'
import { NoticesContext } from './useNotices'

/** How often the open tab looks again. */
const EVERY = 5 * 60_000

/** The list, for the bell's badge and the notifications page alike: on load, when the tab shows, and every 5 minutes while it does. */
export function NoticesProvider({ source, storage = browserStorage, children }: {
  source: (now: number) => Promise<NoticeInputs>; storage?: NoticeStorage; children: ReactNode
}) {
  const [notices, setNotices] = useState<Notice[]>([])
  const [now, setNow] = useState(0)
  const [read, setRead] = useState(() => new Set(loadState(storage).read))

  const refresh = useCallback(async () => {
    const now = Date.now()
    const inputs = await source(now)
    setNotices(refreshNotices(inputs, storage, now))
    setNow(now)
    setRead(new Set(loadState(storage).read))
  }, [source, storage])

  useEffect(() => {
    void refresh()
    const ifShown = () => {
      if (document.visibilityState === 'visible') void refresh()
    }
    document.addEventListener('visibilitychange', ifShown)
    const timer = setInterval(ifShown, EVERY)
    return () => {
      document.removeEventListener('visibilitychange', ifShown)
      clearInterval(timer)
    }
  }, [refresh])

  const readThese = useCallback((ids: string[]) => {
    markRead(storage, ids)
    setRead((before) => new Set([...before, ...ids]))
  }, [storage])
  const later = useCallback((n: Notice) => {
    if (!n.book?.id) return
    remindLater(storage, n.book.id, Date.now())
    setNotices((before) => before.filter((x) => x.id !== n.id))
  }, [storage])
  const again = useCallback(() => void refresh(), [refresh])
  const value = useMemo(() => ({ notices, read, now, readThese, refresh: again, later }), [notices, read, now, readThese, again, later])
  return <NoticesContext.Provider value={value}>{children}</NoticesContext.Provider>
}
