import { useNotices } from './useNotices'

/** The bell beside search: unread count as its badge; opens the notifications page. */
export function Bell({ onOpenList }: { onOpenList: () => void }) {
  const { notices, read } = useNotices()
  const unread = notices.filter((n) => !read.has(n.id)).length
  return (
    <button type="button" className="bell" aria-label={unread > 0 ? `Notifications, ${String(unread)} new` : 'Notifications'} onClick={onOpenList}>
      <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
        <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
      </svg>
      {unread > 0 && <span className="nav-badge" aria-hidden="true">{unread > 9 ? '9+' : unread}</span>}
    </button>
  )
}
