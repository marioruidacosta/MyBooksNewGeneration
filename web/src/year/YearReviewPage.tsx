import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { APP_FILE_PREFIX, APP_NAME } from '../appName'
import { CoverImage } from '../covers/CoverImage'
import { communityMessage } from '../community/api'
import { useEveryReading } from '../readings/useEveryReading'
import type { LibraryStore } from '../sync/store'
import { prefersReducedMotion } from '../ui/motion'
import { problemText } from '../ui/problemText'
import { groupedNumber, scoreText, yearReview } from './readingStats'
import { PICTURE_MOSAIC, cardData, forFriends, pictureFacts, type CardBook, type ReviewCardData, type ReviewFact } from './reviewCard'
import { cardPicture } from './reviewPicture'

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']

/** A number counting up from 0 when first shown, as the app's CountUp (800 ms, even pace); at once with reduced motion. */
function CountUp({ value, format = String }: { value: number; format?: (n: number) => string }) {
  const [shown, setShown] = useState(() => (prefersReducedMotion() ? value : 0))
  useEffect(() => {
    if (prefersReducedMotion()) return setShown(value)
    const start = performance.now()
    let frame = 0
    const step = (now: number) => {
      const t = Math.min(1, (now - start) / 800)
      setShown(Math.floor(value * t))
      if (t < 1) frame = requestAnimationFrame(step)
    }
    frame = requestAnimationFrame(step)
    return () => cancelAnimationFrame(frame)
  }, [value])
  return <>{format(shown)}</>
}

function BigNumber({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="review-number">
      <span className="review-number__value">{children}</span>
      <span className="review-number__label">{label}</span>
    </div>
  )
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <div className="review-fact">
      <span className="review-label">{label}</span>
      <span className="review-fact__value">{value}</span>
    </div>
  )
}

/** A card book's cover: one's own (its photo included), else an https cover, else the generated title cover. */
function CardCover({ book, index, className }: { book: CardBook; index: number; className: string }) {
  return <CoverImage book={{ id: book.bookId ?? `card-${String(index)}`, coverUrl: book.cover, title: book.title, authors: '' }} className={className} />
}

/**
 * A year of reading as a single card, made to be shared as a picture: the app's ReviewCard. Drawn from the card's data,
 * so a friend's published review looks the same; without [onOpen] (a friend's card) its books don't open.
 */
export function ReviewCard({ card: c, onOpen }: { card: ReviewCardData; onOpen?: (id: string) => void }) {
  return (
    <article className="review-card" aria-labelledby="review-title">
      <div>
        <h2 id="review-title" className="review-card__title">My {c.year} in books</h2>
        {c.books === 0 && <p className="review-card__none">No books finished in {c.year}.</p>}
      </div>
      {c.books > 0 && (
        <>
          <div className="review-numbers">
            <BigNumber label={c.books === 1 ? 'book' : 'books'}><CountUp value={c.books} /></BigNumber>
            <BigNumber label="pages"><CountUp value={c.pages} format={groupedNumber} /></BigNumber>
            {c.average !== null && <BigNumber label="average">{`${scoreText(c.average)} ★`}</BigNumber>}
          </div>

          {c.goal !== null && (
            <div className="review-goal">
              <p className="review-goal__text">
                {c.books >= c.goal
                  ? `Reading challenge done: ${String(c.books)} of ${String(c.goal)} 🎉`
                  : `Reading challenge: ${String(c.books)} of ${String(c.goal)} (${String(Math.floor((c.books * 100) / c.goal))}%)`}
              </p>
              <span className="goal-bar review-goal__bar" aria-hidden="true">
                <span style={{ width: `${String(Math.min(100, (c.books / c.goal) * 100))}%` }} />
              </span>
            </div>
          )}

          {c.favourites.length > 0 && (
            <div className="review-favourites">
              <span className="review-label">Favourites</span>
              <div className="review-favourites__row">
                {c.favourites.map((b, i) => {
                  const inside = (
                    <>
                      <CardCover book={b} index={i} className="review-favourite__cover" />
                      <span className="review-favourite__title">{b.title}</span>
                      <span className="review-favourite__stars" aria-hidden="true">
                        {[1, 2, 3, 4, 5].map((n) => (
                          <span key={n} className={n <= (b.rating ?? 0) ? 'review-star review-star--on' : 'review-star'}>★</span>
                        ))}
                      </span>
                    </>
                  )
                  const id = b.bookId
                  return onOpen && id !== null ? (
                    <button key={id} type="button" className="review-favourite" aria-label={b.title} onClick={() => onOpen(id)}>
                      {inside}
                    </button>
                  ) : (
                    <div key={i} className="review-favourite">{inside}</div>
                  )
                })}
                {/* Keep covers the same size when there are fewer than three. */}
                {Array.from({ length: 3 - c.favourites.length }, (_, i) => <span key={`gap-${String(i)}`} />)}
              </div>
            </div>
          )}

          <div className="review-facts">
            {c.longest && <Fact label="Longest" value={`${c.longest.title} · ${groupedNumber(c.longest.pages ?? 0)} pages`} />}
            {c.shortest && <Fact label="Shortest" value={`${c.shortest.title} · ${String(c.shortest.pages)} pages`} />}
            {c.busiestMonth && (
              <Fact
                label="Busiest month"
                value={`${MONTHS[c.busiestMonth.month - 1]} · ${String(c.busiestMonth.books)} ${c.busiestMonth.books === 1 ? 'book' : 'books'}`}
              />
            )}
            {c.topAuthor && <Fact label="Most read author" value={`${c.topAuthor.name} · ${String(c.topAuthor.books)} books`} />}
            {c.first !== null && <Fact label="First of the year" value={c.first} />}
            {c.latest !== null && <Fact label="Latest" value={c.latest} />}
          </div>

          <hr className="review-card__rule" />
          <div className="review-mosaic">
            {c.mosaic.map((b, i) => (
              <CardCover key={`${b.bookId ?? ''} ${String(i)}`} book={b} index={i} className="review-mosaic__cover" />
            ))}
          </div>
          {c.books > c.mosaic.length && <p className="review-card__more">and {c.books - c.mosaic.length} more</p>}
          <p className="review-card__brand">{APP_NAME}</p>
        </>
      )}
    </article>
  )
}

/** What a fact says, as the card puts it: its label and its value. */
function factText(c: ReviewCardData, fact: ReviewFact): [string, string] | null {
  switch (fact) {
    case 'longest': return c.longest && ['Longest', `${c.longest.title} · ${groupedNumber(c.longest.pages ?? 0)} pages`]
    case 'shortest': return c.shortest && ['Shortest', `${c.shortest.title} · ${String(c.shortest.pages)} pages`]
    case 'busiestMonth': return c.busiestMonth && ['Busiest month', `${MONTHS[c.busiestMonth.month - 1]} · ${String(c.busiestMonth.books)} ${c.busiestMonth.books === 1 ? 'book' : 'books'}`]
    case 'topAuthor': return c.topAuthor && ['Most read author', `${c.topAuthor.name} · ${String(c.topAuthor.books)} books`]
    case 'first': return c.first === null ? null : ['First of the year', c.first]
  }
}

/** The picture's size in CSS pixels; drawn twice as large it is 1080 × 1350, a 4:5 picture a chat shows whole. */
const PICTURE = { width: 540, height: 675 }

/**
 * The year in review as a picture to share, as the app's ReviewPicture: 4:5, so a chat (WhatsApp) shows it whole. The
 * big numbers, the challenge, the favourites, two facts and the last covers; the full card stays here and in the community.
 */
export function ReviewPicture({ card: c }: { card: ReviewCardData }) {
  const shown = c.mosaic.slice(-PICTURE_MOSAIC)
  const facts = pictureFacts(c).map((f) => factText(c, f)).filter((f) => f !== null)
  return (
    <div className="review-picture" data-testid="review-picture" style={{ width: `${String(PICTURE.width)}px`, height: `${String(PICTURE.height)}px` }}>
      <p className="review-picture__title">My {c.year} in books</p>
      {c.books === 0 && <p className="review-picture__soft">No books finished in {c.year}.</p>}
      {c.books > 0 && (
        <>
          <div className="review-picture__numbers">
            <div><span className="review-picture__value">{c.books}</span><span className="review-picture__soft">{c.books === 1 ? 'book' : 'books'}</span></div>
            <div><span className="review-picture__value">{groupedNumber(c.pages)}</span><span className="review-picture__soft">pages</span></div>
            {c.average !== null && (
              <div><span className="review-picture__value">{scoreText(c.average)} <span className="review-picture__star">★</span></span><span className="review-picture__soft">average</span></div>
            )}
          </div>
          {c.goal !== null && (
            <div>
              <p className="review-picture__goal">
                {c.books >= c.goal
                  ? `Reading challenge done: ${String(c.books)} of ${String(c.goal)} 🎉`
                  : `Reading challenge: ${String(c.books)} of ${String(c.goal)} (${String(Math.floor((c.books * 100) / c.goal))}%)`}
              </p>
              <span className="review-picture__bar"><span style={{ width: `${String(Math.min(100, (c.books / c.goal) * 100))}%` }} /></span>
            </div>
          )}
          {c.favourites.length > 0 && (
            <div>
              <p className="review-picture__label">Favourites</p>
              <div className="review-picture__favourites">
                {c.favourites.map((b, i) => (
                  <div key={i}>
                    <CardCover book={b} index={i} className="review-picture__cover" />
                    <span className="review-picture__clip review-picture__name">{b.title}</span>
                    <span className="review-picture__stars">
                      {[1, 2, 3, 4, 5].map((n) => <span key={n} className={n <= (b.rating ?? 0) ? 'review-picture__star' : undefined}>★</span>)}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}
          {facts.length > 0 && (
            <div className="review-picture__facts">
              {facts.map(([label, value]) => (
                <div key={label}><p className="review-picture__label">{label}</p><span className="review-picture__clip review-picture__fact">{value}</span></div>
              ))}
            </div>
          )}
          <div className="review-picture__foot">
            <div className="review-picture__mosaic">
              {shown.map((b, i) => <CardCover key={i} book={b} index={100 + i} className="review-picture__tile" />)}
            </div>
            {c.books > shown.length && <span className="review-picture__soft">+{c.books - shown.length}</span>}
            <span className="review-picture__brand">{APP_NAME}</span>
          </div>
        </>
      )}
    </div>
  )
}

const publishedKey = (year: number) => `libravio.review.published.${String(year)}`
const wasPublished = (year: number) => {
  try {
    return localStorage.getItem(publishedKey(year)) === '1'
  } catch {
    return false
  }
}

/** Publishes (or replaces) the year's card for friends: public covers only, books that don't open. */
export function PublishReview({ year, card, publish, photoCopy }: {
  year: number
  card: ReviewCardData
  publish: (card: ReviewCardData) => Promise<unknown>
  /** The public copy of a book's cover photo ("shared-covers/…"), by book id, made if missing; null when it has none. */
  photoCopy?: (bookId: string) => Promise<string | null>
}) {
  const [published, setPublished] = useState(() => wasPublished(year))
  const [busy, setBusy] = useState(false)
  const [note, setNote] = useState<string | null>(null)
  const go = async () => {
    setBusy(true)
    setNote(null)
    try {
      const ids = [...new Set([...card.favourites, ...card.mosaic, card.longest, card.shortest].flatMap((b) => (b?.bookId ? [b.bookId] : [])))]
      const copies = new Map(await Promise.all(ids.map(async (id) => [id, photoCopy ? await photoCopy(id) : null] as const)))
      await publish(forFriends(card, (id) => copies.get(id) ?? null))
      setPublished(true)
      setNote('Published to the community')
      try {
        localStorage.setItem(publishedKey(year), '1')
      } catch {
        // A private window: the button then offers Publish again, which replaces the entry.
      }
    } catch (e) {
      setNote(communityMessage(e))
    } finally {
      setBusy(false)
    }
  }
  return (
    <>
      <button type="button" disabled={busy} onClick={() => void go()}>{published ? 'Published · Update' : 'Publish to community'}</button>
      {note && <p className="hint review-page__note" role="status">{note}</p>}
    </>
  )
}

type Props = {
  store: LibraryStore
  year: number
  onOpen: (id: string) => void
  /** Publishes the card to the community; absent when signed out of it (no button). */
  publish?: (card: ReviewCardData) => Promise<unknown>
  /** The public copy of a shared book's cover photo, sent in its place. */
  photoCopy?: (bookId: string) => Promise<string | null>
}

/** "2026 in review": the year's card, with a button that shares it as a picture (or saves it where sharing can't). */
export function YearReviewPage({ store, year, onOpen, publish, photoCopy }: Props) {
  const books = useEveryReading(store)
  const goalsText = useSyncExternalStore(store.subscribe, () => JSON.stringify(store.goals()))
  const goal = useMemo(() => {
    const g = (JSON.parse(goalsText) as { year: number; goal: number }[]).find((c) => c.year === year && c.goal > 0)
    return g ? g.goal : null
  }, [goalsText, year])
  const review = useMemo(() => cardData(yearReview(books, year, goal)), [books, year, goal])
  const card = useRef<HTMLDivElement>(null)
  const [sharing, setSharing] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)

  const share = async () => {
    if (!card.current) return
    setSharing(true)
    setProblem(null)
    try {
      const file = new File([await cardPicture(card.current, 2)], `${APP_FILE_PREFIX}-${String(year)}.png`, { type: 'image/png' })
      if (typeof navigator.canShare === 'function' && navigator.canShare({ files: [file] })) {
        await navigator.share({ files: [file], title: `My ${String(year)} in books` })
      } else {
        const link = document.createElement('a')
        link.href = URL.createObjectURL(file)
        link.download = file.name
        link.click()
        setTimeout(() => URL.revokeObjectURL(link.href), 10_000)
      }
    } catch (e) {
      // Closing the share sheet is no failure.
      if (!(e instanceof DOMException && e.name === 'AbortError')) setProblem(problemText(e, "Couldn't share the picture. Try again."))
    } finally {
      setSharing(false)
    }
  }

  return (
    <main className="review-page">
      <div className="review-page__head">
        <h1>{year} in review</h1>
        <button type="button" className="quiet" aria-label="Share as a picture" disabled={sharing} onClick={() => void share()}>
          <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
            <circle cx="18" cy="5" r="3" />
            <circle cx="6" cy="12" r="3" />
            <circle cx="18" cy="19" r="3" />
            <path d="m8.6 13.5 6.8 4M15.4 6.5l-6.8 4" />
          </svg>
        </button>
        {publish && <PublishReview year={year} card={review} publish={publish} photoCopy={photoCopy} />}
      </div>
      {problem && <p className="error" role="alert">{problem}</p>}
      <ReviewCard card={review} onOpen={onOpen} />
      {/* The picture Share sends, laid out off screen. */}
      <div ref={card} className="review-picture-stage" aria-hidden="true">
        <ReviewPicture card={review} />
      </div>
    </main>
  )
}
