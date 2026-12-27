import { useEffect, useId, useRef, useState, useSyncExternalStore } from 'react'
import { addBook } from '../add/addBook'
import { CommunityCover, Dialog } from '../community/ui'
import { foundFrom } from '../community/suggestedBook'
import { useCommunity } from '../community/useCommunity'
import { STATUS_LABELS } from '../library/filters'
import type { Book, Status } from '../sync/model'
import { useStore } from '../sync/StoreContext'
import { Icon } from './ClubUi'
import { MAX_CLUB_READINGS, type Club, type ClubSuggestion } from './model'
import { clubCopy } from './openClub'
import { clubReadsText, FIVE_BOOKS, suggestedText, togetherText } from './text'
import { Totals, VoteButtons } from './Votes'

/** One of the club's books: what it is, what the club thinks of it while it is a suggestion, and my library. */
export function BookDetails({ club, id, waiting, problem, onVote, onStart, onRemove, onAdded, onClose }: {
  club: Club
  /** The book's id in the club. */
  id: number
  waiting: boolean
  /** Why my vote could not be sent. */
  problem: string | null
  onVote: (suggestion: ClubSuggestion, like: boolean | null) => void
  onStart: (suggestion: ClubSuggestion) => void
  onRemove: (suggestion: ClubSuggestion) => void
  /** A book the club is reading is in my library now. */
  onAdded: () => void
  onClose: () => void
}) {
  const { api, nav } = useCommunity()
  const store = useStore()
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const [added, setAdded] = useState(false)
  const suggestion = club.suggestions.find((s) => s.id === id)
  const reading = club.readings.find((r) => r.id === id)
  const earlier = club.earlier.find((e) => e.id === id)
  const book = (suggestion ?? reading ?? earlier)?.book
  if (!book) return null

  const mine = books.find((b) => b.id === reading?.copy) ?? clubCopy(book, books)
  const bySelf = suggestion?.by?.id === api.me
  const note = suggestion ? suggestion.by && suggestedText(suggestion.by, api.me)
    : reading ? clubReadsText(reading.finishBy, new Date())
      : earlier ? togetherText(earlier.endedAt) : null
  const add = (status: Status) => {
    setAdded(true)
    addBook(store, foundFrom(book), Date.now(), status)
    if (reading) onAdded()
  }
  return (
    <Dialog
      title={book.title} onClose={onClose} sheet
      head={(title) => (
        <div className="club-details__head">
          <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} className="club-cover club-cover--large" />
          <div>
            {title}
            {book.authors && <p className="club-soft">{book.authors}</p>}
            {book.pages !== null && <p className="club-soft club-details__more">{book.pages} pages</p>}
            {note && <p className="club-soft club-details__more">{note}</p>}
          </div>
          <button type="button" className="club-icon-button" aria-label="Close" onClick={onClose}><Icon name="close" /></button>
        </div>
      )}
    >
      {book.blurb && <p className="club-details__blurb">{book.blurb}</p>}
      {suggestion && (
        <section className="club-details__part">
          <h3>{club.organiser || bySelf ? 'What members think' : 'Should the club read it?'}</h3>
          {club.organiser || bySelf ? <Totals suggestion={suggestion} /> : <VoteButtons suggestion={suggestion} onVote={(like) => onVote(suggestion, like)} />}
          {club.organiser && (
            <button type="button" className="primary club-details__start" disabled={waiting || club.readings.length >= MAX_CLUB_READINGS} onClick={() => onStart(suggestion)}>
              Start reading
            </button>
          )}
          {club.organiser && club.readings.length >= MAX_CLUB_READINGS && <p className="club-soft club-details__full">{FIVE_BOOKS}</p>}
        </section>
      )}
      {mine ? <InMyLibrary book={mine} focus={added} onOpen={() => nav.openBook(mine.id, `club:${club.id}`)} /> : (
        <section className="club-details__part">
          <h3>Add to my library</h3>
          <div className="club-pair">
            <button type="button" className={suggestion && club.organiser ? undefined : 'primary'} onClick={() => add('TO_READ')}>To read</button>
            <button type="button" onClick={() => add('WISHLIST')}>To buy</button>
          </div>
        </section>
      )}
      {problem && <p className="error" role="alert">{problem}</p>}
      {suggestion && (club.organiser || bySelf) && (
        <button type="button" className="club-details__remove" disabled={waiting} onClick={() => onRemove(suggestion)}>Remove suggestion</button>
      )}
    </Dialog>
  )
}

/** [focus]: it stands where the button just pressed was, and takes its focus. */
function InMyLibrary({ book, focus, onOpen }: { book: Book; focus: boolean; onOpen: () => void }) {
  const text = useId()
  const button = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    if (focus) button.current?.focus()
  }, [focus])
  return (
    <div className="club-details__mine">
      <Icon name="check" />
      <span id={text}>In your library · {STATUS_LABELS[book.status]}</span>
      <button type="button" ref={button} aria-describedby={text} onClick={onOpen}>Open</button>
    </div>
  )
}
