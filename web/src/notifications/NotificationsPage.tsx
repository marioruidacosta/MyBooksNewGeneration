import { Avatar, CommunityCover } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import { ago, noticeParts, type Notice, type NoticeKind, type NoticeTarget } from './notices'
import { useNotices } from './useNotices'

const SPARK = 'M12 3v4M12 17v4M3 12h4M17 12h4M5.6 5.6l2.8 2.8M15.6 15.6l2.8 2.8M5.6 18.4l2.8-2.8M15.6 8.4l2.8-2.8'
/** Rows not about a person: an icon in the avatar's place. */
const ICONS: Partial<Record<NoticeKind, string>> = {
  'year-review': 'M12 2l2.9 6.9L22 9.3l-5.5 4.7L18.2 21 12 17.3 5.8 21l1.7-7L2 9.3l7.1-.4z',
  stalled: 'M4 4.5A2.5 2.5 0 0 1 6.5 2H20v17H6.5A2.5 2.5 0 0 0 4 21.5zM4 19.5V4.5',
  'favourite-author': SPARK,
  'favourite-publisher': SPARK,
  edition: SPARK,
}
const BELL = 'M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9'

function Row({ n, unread, now, onClick }: { n: Notice; unread: boolean; now: number; onClick: () => void }) {
  return (
    <li>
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
    </li>
  )
}

type Props = { onOpen: (target: NoticeTarget) => void; onFavouriteAuthors: () => void; onFavouritePublishers: () => void }

/** The notifications page: newest first; a row read is a row tapped (it then opens), or all with Mark all read. */
export function NotificationsPage({ onOpen, onFavouriteAuthors, onFavouritePublishers }: Props) {
  const { notices, read, now, readThese } = useNotices()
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
            <Row key={n.id} n={n} unread={!read.has(n.id)} now={now} onClick={() => { readThese([n.id]); onOpen(n.target) }} />
          ))}
        </ul>
      )}
      <div className="notifications-page__favourites">
        <button type="button" className="quiet" onClick={onFavouriteAuthors}>Favourite authors</button>
        <button type="button" className="quiet" onClick={onFavouritePublishers}>Favourite publishers</button>
      </div>
    </main>
  )
}
