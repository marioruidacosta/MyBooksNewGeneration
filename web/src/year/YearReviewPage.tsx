import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react'
import { APP_FILE_PREFIX, APP_NAME } from '../appName'
import { CoverImage } from '../covers/CoverImage'
import type { LibraryStore } from '../sync/store'
import { prefersReducedMotion } from '../ui/motion'
import { groupedNumber, scoreText, yearReview, type YearReview } from './readingStats'
import { cardPicture } from './reviewPicture'

/** How many covers the review's mosaic shows (the app's MOSAIC). */
const MOSAIC = 24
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

/** A year of reading as a single card, made to be shared as a picture: the app's ReviewCard. */
export function ReviewCard({ review: r, onOpen }: { review: YearReview; onOpen: (id: string) => void }) {
  const topAuthor = r.stats.topAuthors[0]
  return (
    <article className="review-card" aria-labelledby="review-title">
      <div>
        <h2 id="review-title" className="review-card__title">My {r.stats.year} in books</h2>
        {r.books.length === 0 && <p className="review-card__none">No books finished in {r.stats.year}.</p>}
      </div>
      {r.books.length > 0 && (
        <>
          <div className="review-numbers">
            <BigNumber label={r.stats.books === 1 ? 'book' : 'books'}><CountUp value={r.stats.books} /></BigNumber>
            <BigNumber label="pages"><CountUp value={r.stats.pages} format={groupedNumber} /></BigNumber>
            {r.stats.averageScore !== null && <BigNumber label="average">{`${scoreText(r.stats.averageScore)} ★`}</BigNumber>}
          </div>

          {r.goal !== null && (
            <div className="review-goal">
              <p className="review-goal__text">
                {r.stats.books >= r.goal
                  ? `Reading challenge done: ${String(r.stats.books)} of ${String(r.goal)} 🎉`
                  : `Reading challenge: ${String(r.stats.books)} of ${String(r.goal)} (${String(Math.floor((r.stats.books * 100) / r.goal))}%)`}
              </p>
              <span className="goal-bar review-goal__bar" aria-hidden="true">
                <span style={{ width: `${String(Math.min(100, (r.stats.books / r.goal) * 100))}%` }} />
              </span>
            </div>
          )}

          {r.favourites.length > 0 && (
            <div className="review-favourites">
              <span className="review-label">Favourites</span>
              <div className="review-favourites__row">
                {r.favourites.map((b) => (
                  <button key={b.id} type="button" className="review-favourite" aria-label={b.title} onClick={() => onOpen(b.id)}>
                    <CoverImage book={b} className="review-favourite__cover" />
                    <span className="review-favourite__title">{b.title}</span>
                    <span className="review-favourite__stars" aria-hidden="true">
                      {[1, 2, 3, 4, 5].map((n) => (
                        <span key={n} className={n <= (b.rating ?? 0) ? 'review-star review-star--on' : 'review-star'}>★</span>
                      ))}
                    </span>
                  </button>
                ))}
                {/* Keep covers the same size when there are fewer than three. */}
                {Array.from({ length: 3 - r.favourites.length }, (_, i) => <span key={i} />)}
              </div>
            </div>
          )}

          <div className="review-facts">
            {r.longest && <Fact label="Longest" value={`${r.longest.title} · ${groupedNumber(r.longest.pageCount ?? 0)} pages`} />}
            {r.shortest && <Fact label="Shortest" value={`${r.shortest.title} · ${String(r.shortest.pageCount)} pages`} />}
            {r.busiestMonth !== null && (
              <Fact
                label="Busiest month"
                value={`${MONTHS[r.busiestMonth - 1]} · ${String(r.stats.perMonth[r.busiestMonth - 1])} ${r.stats.perMonth[r.busiestMonth - 1] === 1 ? 'book' : 'books'}`}
              />
            )}
            {topAuthor && topAuthor[1] > 1 && <Fact label="Most read author" value={`${topAuthor[0]} · ${String(topAuthor[1])} books`} />}
            {r.books[0] && <Fact label="First of the year" value={r.books[0].title} />}
            {r.books.length > 1 && <Fact label="Latest" value={r.books[r.books.length - 1].title} />}
          </div>

          <hr className="review-card__rule" />
          <div className="review-mosaic">
            {r.books.slice(-MOSAIC).map((b) => (
              <CoverImage key={b.id} book={b} className="review-mosaic__cover" />
            ))}
          </div>
          {r.books.length > MOSAIC && <p className="review-card__more">and {r.books.length - MOSAIC} more</p>}
          <p className="review-card__brand">{APP_NAME}</p>
        </>
      )}
    </article>
  )
}

type Props = {
  store: LibraryStore
  year: number
  onOpen: (id: string) => void
}

/** "2026 in review": the year's card, with a button that shares it as a picture (or saves it where sharing can't). */
export function YearReviewPage({ store, year, onOpen }: Props) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const goalsText = useSyncExternalStore(store.subscribe, () => JSON.stringify(store.goals()))
  const goal = useMemo(() => {
    const g = (JSON.parse(goalsText) as { year: number; goal: number }[]).find((c) => c.year === year && c.goal > 0)
    return g ? g.goal : null
  }, [goalsText, year])
  const review = useMemo(() => yearReview(books, year, goal), [books, year, goal])
  const card = useRef<HTMLDivElement>(null)
  const [sharing, setSharing] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)

  const share = async () => {
    if (!card.current) return
    setSharing(true)
    setProblem(null)
    try {
      const file = new File([await cardPicture(card.current)], `${APP_FILE_PREFIX}-${String(year)}.png`, { type: 'image/png' })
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
      if (!(e instanceof DOMException && e.name === 'AbortError')) setProblem(`Couldn't share: ${e instanceof Error ? e.message : 'unknown error'}`)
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
      </div>
      {problem && <p className="error" role="alert">{problem}</p>}
      <div ref={card}>
        <ReviewCard review={review} onOpen={onOpen} />
      </div>
    </main>
  )
}
