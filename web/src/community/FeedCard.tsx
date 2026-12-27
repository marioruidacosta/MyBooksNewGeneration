import { useState, useSyncExternalStore } from 'react'
import { addBook } from '../add/addBook'
import type { Status } from '../sync/model'
import { STATUS_LABELS } from '../library/filters'
import { useStore } from '../sync/StoreContext'
import { findInLibrary } from '../text/keys'
import { useToast } from '../ui/toastContext'
import { communityMessage } from './api'
import { useCommunity } from './useCommunity'
import { REPORT_REASONS, type BrainshelfDayCard, type FeedBook, type FeedEntry, type Person, type ReportReason } from './model'
import { actionText, groupText, relativeTime, starsLabel, starsText, type FeedItem } from './text'
import { foundFrom } from './suggestedBook'
import { SuggestDialog } from './SuggestDialog'
import { Avatar, CommunityCover, Dialog, PersonLink, PersonRow } from './ui'
import { useLoaded } from './useLoaded'
import { groupedNumber, scoreText } from '../year/readingStats'
import type { ReviewCardData } from '../year/reviewCard'
import { ReviewCard } from '../year/YearReviewPage'
import { DEFAULT_SHARE_LABELS } from '../brainshelf/core/shareText'

const REPORT_DETAILS_MAX = 1000

/** Adds a reader's book to the library, or opens the copy already there. */
function BookAction({ book }: { book: FeedBook }) {
  const store = useStore()
  const { nav } = useCommunity()
  const toast = useToast()
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const mine = findInLibrary({ isbn: book.isbn, title: book.title, authors: book.authors }, books)
  if (mine) {
    return (
      <button type="button" className="feed-book__mine" onClick={() => nav.openBook(mine.id, 'community')}>
        ✓ In your library · {STATUS_LABELS[mine.status]}
      </button>
    )
  }
  const add = (status: Status) => {
    const { id } = addBook(store, foundFrom(book), Date.now(), status)
    toast.show(`Added to ${STATUS_LABELS[status]}`, { label: 'Open', run: () => nav.openBook(id, 'community') })
  }
  return (
    <span className="feed-book__add">
      <button type="button" className="primary" onClick={() => add('TO_READ')}>To read</button>
      <button type="button" onClick={() => add('WISHLIST')}>To buy</button>
    </span>
  )
}

/** The book in its own panel: cover, title, author and pages, progress, the blurb, and what to do with it. */
function BookPanel({ book, progress, onSuggest }: { book: FeedBook; progress: number | null; onSuggest?: () => void }) {
  const details = [book.authors, book.pages !== null ? `${book.pages} pages` : null].filter(Boolean).join(' · ')
  return (
    <div className="feed-book">
      <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} className="feed-book__cover" />
      <div className="feed-book__text">
        <p className="feed-book__title">{book.title}</p>
        {details && <p className="feed-book__details">{details}</p>}
        {progress !== null && (
          <span
            className="feed-progress"
            role="progressbar"
            aria-label={`Progress in ${book.title}`}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={progress}
          >
            <span style={{ width: `${Math.min(100, Math.max(0, progress))}%` }} />
          </span>
        )}
        {book.blurb && <p className="feed-book__blurb">{book.blurb}</p>}
        <BookAction book={book} />
        {onSuggest && (
          <button type="button" className="quiet feed-book__suggest" aria-label={`Suggest ${book.title} to a friend`} onClick={onSuggest}>
            Suggest to a friend
          </button>
        )}
      </div>
    </div>
  )
}

/** A review, cut to a few lines until asked for more. */
function Review({ text }: { text: string }) {
  const [open, setOpen] = useState(false)
  const long = text.length > 240
  return (
    <blockquote className={`feed-review ${long && !open ? 'feed-review--cut' : ''}`.trim()}>
      <p>{text}</p>
      {long && (
        <button type="button" className="quiet" aria-expanded={open} onClick={() => setOpen((o) => !o)}>
          {open ? 'Show less' : 'Show more'}
        </button>
      )}
    </blockquote>
  )
}

function LikersDialog({ activity, onClose }: { activity: number; onClose: () => void }) {
  const { api } = useCommunity()
  const { data, error, loading } = useLoaded(() => api.likers(activity), String(activity))
  return (
    <Dialog title="Liked by" onClose={onClose}>
      {loading && <p className="loading-inline">Loading…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {data && <ul className="person-list">{data.map((p) => <PersonRow key={p.id} person={p} />)}</ul>}
      <div className="dialog__actions">
        <button type="button" onClick={onClose}>Close</button>
      </div>
    </Dialog>
  )
}

/** Reports a person, or one of their posts. */
export function ReportDialog({
  person, activity = null, note = '', onClose,
}: { person: Person; activity?: number | null; note?: string; onClose: () => void }) {
  const { api } = useCommunity()
  const toast = useToast()
  const [reason, setReason] = useState<ReportReason>('spam')
  const [details, setDetails] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const send = async () => {
    setBusy(true)
    setError(null)
    try {
      // A suggestion's note isn't kept with the report otherwise.
      const sent = note.trim()
        ? [details.trim(), `Note on the suggestion: ${note.trim()}`].filter(Boolean).join('\n\n').slice(0, REPORT_DETAILS_MAX)
        : details
      await api.report(person.id, reason, sent, activity)
      toast.show('Thanks. Your report was sent.')
      onClose()
    } catch (e) {
      setError(communityMessage(e))
      setBusy(false)
    }
  }
  return (
    <Dialog title={`Report ${person.displayName}`} onClose={onClose}>
      <fieldset className="report-reasons">
        <legend>What's wrong?</legend>
        {REPORT_REASONS.map((r) => (
          <label key={r.id}>
            <input type="radio" name="report-reason" checked={reason === r.id} onChange={() => setReason(r.id)} />
            {r.label}
          </label>
        ))}
      </fieldset>
      <label className="dialog__field">
        Anything to add? (optional)
        <textarea value={details} maxLength={REPORT_DETAILS_MAX} rows={3} onChange={(e) => setDetails(e.target.value)} />
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="dialog__actions">
        <button type="button" className="quiet" onClick={onClose}>Cancel</button>
        <button type="button" className="primary" disabled={busy} onClick={() => void send()}>Send report</button>
      </div>
    </Dialog>
  )
}

/** "42 books · 12 300 pages · 4.1 ★", as on the card. */
export const yearReviewNumbers = (c: ReviewCardData) =>
  [`${String(c.books)} ${c.books === 1 ? 'book' : 'books'}`, `${groupedNumber(c.pages)} pages`, c.average === null ? null : `${scoreText(c.average)} ★`]
    .filter((x) => x !== null)
    .join(' · ')

/** A published year in review in the feed: its numbers, and the whole card on request. */
function YearReviewPanel({ card }: { card: ReviewCardData }) {
  const [open, setOpen] = useState(false)
  return (
    <div className="feed-review">
      <p className="feed-review__title">My {card.year} in books</p>
      <p className="feed-review__numbers">{yearReviewNumbers(card)}</p>
      <button type="button" className="quiet" onClick={() => setOpen(true)}>See the card</button>
      {open && (
        <Dialog title={`${String(card.year)} in review`} onClose={() => setOpen(false)}>
          <ReviewCard card={card} />
        </Dialog>
      )}
    </div>
  )
}

/** "340 pts · 🔥5"; no flame without a streak. */
const brainshelfDayNumbers = (d: BrainshelfDayCard) =>
  [`${String(d.score)} pts`, d.streak > 0 ? `🔥${String(d.streak)}` : null].filter((x) => x !== null).join(' · ')

/** A posted Brainshelf day: one mark per game, the points and the streak, and a way into the game. */
function BrainshelfDayPanel({ day }: { day: BrainshelfDayCard }) {
  const { nav } = useCommunity()
  return (
    <div className="feed-review feed-day">
      <p className="feed-day__marks">{day.marks.map((m) => DEFAULT_SHARE_LABELS.mark(m)).join('')}</p>
      <p className="feed-review__numbers">{brainshelfDayNumbers(day)}</p>
      {nav.openBrainshelf && <button type="button" className="quiet" onClick={nav.openBrainshelf}>Play Brainshelf</button>}
    </div>
  )
}

function EntryCard({ entry, onChange, now }: { entry: FeedEntry; onChange: (entry: FeedEntry) => void; now: number }) {
  const { api, profile } = useCommunity()
  const toast = useToast()
  const [dialog, setDialog] = useState<'likers' | 'report' | 'suggest' | null>(null)
  const [busy, setBusy] = useState(false)
  const mine = entry.actor.id === api.me
  const stars = starsText(entry.rating)
  const canLike = profile !== null

  const toggleLike = async () => {
    if (busy) return
    setBusy(true)
    const liked = !entry.likedByMe
    onChange({ ...entry, likedByMe: liked, likeCount: Math.max(0, entry.likeCount + (liked ? 1 : -1)) })
    try {
      await (liked ? api.like(entry.id) : api.unlike(entry.id))
    } catch (e) {
      onChange(entry)
      toast.show(communityMessage(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <li className="feed-card" data-entry={entry.id}>
      <div className="feed-card__head">
        <Avatar person={entry.actor} />
        <p className="feed-card__line">
          <PersonLink person={entry.actor} /> {actionText(entry)}
          <time className="feed-card__time" dateTime={entry.createdAtText}>{relativeTime(entry.createdAt, now)}</time>
        </p>
      </div>
      {stars && <p className="feed-stars" role="img" aria-label={starsLabel(entry.rating) ?? undefined}>{stars}</p>}
      {entry.kind === 'reviewed' && entry.review && <Review text={entry.review} />}
      {entry.book && (
        <BookPanel
          book={entry.book}
          progress={entry.kind === 'progress' ? entry.progress : null}
          onSuggest={canLike ? () => setDialog('suggest') : undefined}
        />
      )}
      {entry.yearReview && <YearReviewPanel card={entry.yearReview} />}
      {entry.brainshelfDay && <BrainshelfDayPanel day={entry.brainshelfDay} />}
      <div className="feed-card__actions">
        {!mine && (
          <button
            type="button"
            className={`feed-like ${entry.likedByMe ? 'feed-like--on' : ''}`.trim()}
            aria-pressed={entry.likedByMe}
            aria-label={entry.book ? `Like ${entry.actor.displayName}'s update on ${entry.book.title}` : `Like ${entry.actor.displayName}'s update`}
            disabled={!canLike}
            onClick={() => void toggleLike()}
          >
            {entry.likedByMe ? '♥' : '♡'}
          </button>
        )}
        {entry.likeCount > 0 && (
          <button type="button" className="quiet feed-likes" onClick={() => setDialog('likers')}>
            {entry.likeCount === 1 ? '1 like' : `${entry.likeCount} likes`}
          </button>
        )}
        {!mine && (
          <button type="button" className="quiet feed-report" onClick={() => setDialog('report')}>Report</button>
        )}
      </div>
      {dialog === 'likers' && <LikersDialog activity={entry.id} onClose={() => setDialog(null)} />}
      {dialog === 'report' && <ReportDialog person={entry.actor} activity={entry.id} onClose={() => setDialog(null)} />}
      {dialog === 'suggest' && entry.book && <SuggestDialog book={entry.book} onClose={() => setDialog(null)} />}
    </li>
  )
}

/** Several books someone added at once: up to four covers and "+N", which shows them all. */
function GroupCard({ item, now }: { item: Extract<FeedItem, { type: 'group' }>; now: number }) {
  const [open, setOpen] = useState(false)
  const [book, setBook] = useState<FeedBook | null>(null)
  const [suggesting, setSuggesting] = useState<FeedBook | null>(null)
  const { profile } = useCommunity()
  const shown = open ? item.entries : item.entries.slice(0, 4)
  const more = item.entries.length - shown.length
  return (
    <li className="feed-card" data-entry={item.entries.map((e) => e.id).join(' ')}>
      <div className="feed-card__head">
        <Avatar person={item.actor} />
        <p className="feed-card__line">
          <PersonLink person={item.actor} /> {groupText(item.kind, item.entries.length)}
          <time className="feed-card__time" dateTime={item.entries[0].createdAtText}>
            {relativeTime(item.entries[0].createdAt, now)}
          </time>
        </p>
      </div>
      <div className="feed-group">
        {shown.map((e) => {
          const b = e.book
          return b && (
            <button key={e.id} type="button" className="feed-group__cover" aria-label={`Open ${b.title}`} onClick={() => setBook(b)}>
              <CommunityCover title={b.title} authors={b.authors} url={b.coverUrl} />
            </button>
          )
        })}
        {more > 0 && (
          <button type="button" className="feed-group__more" aria-label={`Show ${more} more books`} onClick={() => setOpen(true)}>
            +{more}
          </button>
        )}
      </div>
      {book && (
        <Dialog title={book.title} onClose={() => setBook(null)}>
          <BookPanel
            book={book}
            progress={null}
            onSuggest={profile ? () => { setSuggesting(book); setBook(null) } : undefined}
          />
          <div className="dialog__actions">
            <button type="button" onClick={() => setBook(null)}>Close</button>
          </div>
        </Dialog>
      )}
      {suggesting && <SuggestDialog book={suggesting} onClose={() => setSuggesting(null)} />}
    </li>
  )
}

export function FeedList({
  items, onChange, now = Date.now(),
}: { items: FeedItem[]; onChange: (entry: FeedEntry) => void; now?: number }) {
  return (
    <ul className="feed-list">
      {items.map((item) =>
        item.type === 'single'
          ? <EntryCard key={item.key} entry={item.entry} onChange={onChange} now={now} />
          : <GroupCard key={item.key} item={item} now={now} />,
      )}
    </ul>
  )
}
