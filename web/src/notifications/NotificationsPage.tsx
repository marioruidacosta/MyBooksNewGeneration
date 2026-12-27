import { useSyncExternalStore, type ReactNode } from 'react'
import { Avatar, CommunityCover } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { LENT_CHOICES, lentDays, setLentDays } from './lentReminder'
import { ago, noticeParts, type Notice, type NoticeKind, type NoticeTarget } from './notices'
import { useNotices } from './useNotices'

const SPARK = 'M12 3v4M12 17v4M3 12h4M17 12h4M5.6 5.6l2.8 2.8M15.6 15.6l2.8 2.8M5.6 18.4l2.8-2.8M15.6 8.4l2.8-2.8'
/** Rows not about a person: an icon in the avatar's place. */
const ICONS: Partial<Record<NoticeKind, string>> = {
  'year-review': 'M12 2l2.9 6.9L22 9.3l-5.5 4.7L18.2 21 12 17.3 5.8 21l1.7-7L2 9.3l7.1-.4z',
  stalled: 'M4 4.5A2.5 2.5 0 0 1 6.5 2H20v17H6.5A2.5 2.5 0 0 0 4 21.5zM4 19.5V4.5',
  // An open hand.
  lent: 'M3 14h3l3 3h5a1.8 1.8 0 0 0 0-3.6h-3M14 15.5l4.6-2.2a1.7 1.7 0 0 1 1.6 3L13 21H6l-3-2M8 9.5V4h8v6',
  'favourite-author': SPARK,
  'favourite-publisher': SPARK,
  edition: SPARK,
  'club-started': 'M9 12a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 19.5c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5M16 5.2a3.5 3.5 0 0 1 0 6.6M18 14.3c2.2.7 3.5 2.5 3.5 5.2',
}
const BELL = 'M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9'

function Row({ n, unread, now, onClick, actions }: { n: Notice; unread: boolean; now: number; onClick: () => void; actions?: ReactNode }) {
  return (
    <li className={unread && actions ? 'notice-item--unread' : undefined}>
      <button type="button" className={unread ? 'notice-row notice-row--unread' : 'notice-row'} onClick={onClick}>
        {n.who ? <Avatar person={{ displayName: n.who.name, avatarUrl: n.who.avatarUrl }} size={48} /> : (
          <span className="notice-row__icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
              <path d={ICONS[n.kind] ?? BELL} />
            </svg>
          </span>
        )}
        <span className="notice-row__body">
          <span className="notice-row__text">
            {noticeParts(n).map((p, i) => (p.strong ? <strong key={i}>{p.text}</strong> : <span key={i}>{p.text}</span>))}
          </span>
          <span className="notice-row__when">{ago(n.at, Math.max(now, n.at))}</span>
        </span>
        {n.book && (n.book.id !== null
          ? <CoverImage book={{ id: n.book.id, coverUrl: n.book.cover, title: n.book.title, authors: n.book.authors }} className="notice-row__cover" />
          : <CommunityCover title={n.book.title} authors={n.book.authors} url={n.book.cover} className="notice-row__cover" />)}
        {unread && <span className="notice-row__dot" aria-label="Unread" />}
      </button>
      {actions && <div className="notice-row__actions">{actions}</div>}
    </li>
  )
}

type Props = { store: LibraryStore; onOpen: (target: NoticeTarget) => void; onFavouriteAuthors: () => void; onFavouritePublishers: () => void }

/** The notifications page: newest first; a row read is a row tapped (it then opens), or all with Mark all read. */
export function NotificationsPage({ store, onOpen, onFavouriteAuthors, onFavouritePublishers }: Props) {
  const { notices, read, now, readThese, refresh, later } = useNotices()
  const toast = useToast()
  const days = useSyncExternalStore(store.subscribe, () => lentDays(store))
  const returned = (id: string) => {
    const before = store.book(id)
    if (!before) return
    store.edit('books', id, { lent_to: null, lent_on: null })
    refresh()
    toast.show(`“${before.title}” is back`, {
      label: 'Undo',
      run: () => {
        store.edit('books', id, { lent_to: before.lentTo, lent_on: before.lentOn })
        refresh()
      },
    }, { focus: true })
  }
  const unread = notices.filter((n) => !read.has(n.id)).map((n) => n.id)
  return (
    <main className="notifications-page">
      <div className="notifications-page__head">
        <h1>Notifications</h1>
        {unread.length > 0 && <button type="button" className="quiet" onClick={() => readThese(unread)}>Mark all read</button>}
      </div>
      {notices.length === 0 ? <p className="hint">Nothing new</p> : (
        <ul className="notice-list">
          {notices.map((n) => (
            <Row
              key={n.id} n={n} unread={!read.has(n.id)} now={now} onClick={() => { readThese([n.id]); onOpen(n.target) }}
              actions={n.kind === 'lent' && n.book?.id ? (
                <>
                  <button type="button" className="quiet" onClick={() => returned(n.book?.id ?? '')}>Returned</button>
                  <button type="button" className="quiet" onClick={() => later(n)}>Remind me later</button>
                </>
              ) : undefined}
            />
          ))}
        </ul>
      )}
      <label className="notifications-page__lent">
        Ask about lent books after
        <select
          value={days === null ? 'never' : String(days)}
          onChange={(e) => {
            setLentDays(store, e.target.value === 'never' ? null : Number(e.target.value))
            refresh()
          }}
        >
          {LENT_CHOICES.map((d) => <option key={String(d)} value={d === null ? 'never' : String(d)}>{d === null ? 'Never' : `${String(d)} days`}</option>)}
        </select>
      </label>
      <div className="notifications-page__favourites">
        <button type="button" className="quiet" onClick={onFavouriteAuthors}>Favourite authors</button>
        <button type="button" className="quiet" onClick={onFavouritePublishers}>Favourite publishers</button>
      </div>
    </main>
  )
}
