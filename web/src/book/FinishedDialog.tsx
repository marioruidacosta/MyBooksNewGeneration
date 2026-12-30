import { useEffect, useId, useRef, useState, type CSSProperties } from 'react'
import { Dialog } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import { everyReading } from '../readings/keep'
import { BOOK_LIMITS } from '../sync/limits'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { countText, pace, paceText, percent, readIn } from '../year/challenge'
import { addToNotes } from './notes'

const PIECES = Array.from({ length: 28 }, (_, i) => i)

/** The app's burst over the cover, once; none with reduced motion (theme.css). */
function Confetti() {
  return (
    <span className="finished__confetti" aria-hidden="true">
      {PIECES.map((i) => (
        <i
          key={i}
          style={{ '--x': `${String(((i * 47) % 100) - 50)}%`, '--up': `${String(3 + ((i * 29) % 7))}rem`, '--turn': `${String(((i * 83) % 9) * 90 - 360)}deg` } as CSSProperties}
        />
      ))}
    </span>
  )
}

/** "Finished!", as the app's: the cover, what the book means for the year, its score and what to remember of it. */
export function FinishedDialog({ store, book, onSetGoal, onClose }: {
  store: LibraryStore
  book: Book
  /** Opens the Challenges page, offered while this year has no goal. */
  onSetGoal?: () => void
  onClose: () => void
}) {
  const fieldId = useId()
  const [memory, setMemory] = useState('')
  const typed = useRef('')
  // Saved however the dialog goes away: Done, Escape, a click outside or another page.
  useEffect(
    () => () => {
      const now = store.book(book.id)
      if (!now) return
      const notes = addToNotes(now.notes, typed.current)
      if (notes !== now.notes) store.edit('books', book.id, { notes })
    },
    [store, book.id],
  )

  const today = new Date()
  // A book finished on a day that isn't known counts toward no year.
  const year = book.dateRead === null ? null : new Date(book.dateRead).getFullYear()
  const read = year === null ? 0 : readIn(everyReading(store), year).length
  const goal = year === null ? 0 : (store.goal(year) ?? 0)
  const challenge = year !== null && goal > 0 ? { year, goal, read } : null

  return (
    <Dialog
      title="Finished!"
      onClose={onClose}
      head={(heading) => (
        <div className="finished__head">
          <span aria-hidden="true">🎉</span>
          {heading}
        </div>
      )}
    >
      <div className="finished">
        <Confetti />
        <CoverImage book={book} className="finished__cover" />
        <p className="finished__title">{book.title}</p>
        {year !== null && <p>{challenge ? `${countText(challenge)} · ${paceText(pace(challenge, today))}` : `That's ${read === 1 ? '1 book' : `${String(read)} books`} in ${String(year)}`}</p>}
        {challenge && (
          <span className="goal-bar" aria-hidden="true">
            <span style={{ width: `${String(percent(challenge))}%` }} />
          </span>
        )}
        <div role="group" aria-label="Your score">
          <span className="finished__label">Your score</span>
          <span className="stars-edit">
            {[1, 2, 3, 4, 5].map((n) => (
              <button
                key={n}
                type="button"
                className={`star-btn ${book.rating !== null && n <= book.rating ? 'star-btn--on' : ''}`}
                aria-label={n === 1 ? '1 star' : `${String(n)} stars`}
                aria-pressed={book.rating === n}
                onClick={() => store.edit('books', book.id, { rating: n })}
              >
                {book.rating !== null && n <= book.rating ? '★' : '☆'}
              </button>
            ))}
          </span>
        </div>
        <div className="finished__memory">
          <label htmlFor={fieldId}>What will you remember?</label>
          <textarea
            id={fieldId}
            rows={3}
            maxLength={Math.max(0, BOOK_LIMITS.notes - book.notes.length - 2)}
            aria-describedby={`${fieldId}-hint`}
            value={memory}
            onChange={(e) => {
              typed.current = e.target.value
              setMemory(e.target.value)
            }}
          />
          <small id={`${fieldId}-hint`}>Goes to your private notes.</small>
        </div>
      </div>
      <div className="dialog__actions">
        {!challenge && year === today.getFullYear() && onSetGoal && (
          <button
            type="button"
            className="quiet"
            onClick={() => {
              onClose()
              onSetGoal()
            }}
          >
            Set a goal
          </button>
        )}
        <button type="button" className="primary" onClick={onClose}>
          Done
        </button>
      </div>
    </Dialog>
  )
}
