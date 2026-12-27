import { useState } from 'react'
import { CommunityCover } from '../community/ui'
import { Face, Icon } from './ClubUi'
import type { ClubMember, ClubProgress, Reading } from './model'
import { copyText, daysLeftText, finishText, NO_COPY, NO_DATE, notStartedText, pinPlaces, PRIVATE_BOOK, progressText, startedText } from './text'

type Reader = { member: ClubMember; name: string; mine: boolean; progress: ClubProgress }

/** A line from the first page to the end, with the picture of each member whose place is known. */
function Track({ readers }: { readers: Reader[] }) {
  const placed = readers
    .flatMap((r) => (r.progress.percent === null ? [] : [{ ...r, percent: r.progress.percent }]))
    .sort((a, b) => a.percent - b.percent)
  const places = pinPlaces(placed.map((r) => r.percent))
  const mine = placed.findIndex((r) => r.mine)
  const said = placed.map((r) => `${r.name}: ${progressText(r.progress)}`).join(', ')
  return (
    <>
      <div className="club-track" {...(said === '' ? { 'aria-hidden': true } : { role: 'img', 'aria-label': said })}>
        {mine >= 0 && <span className="club-track__mine" style={{ '--at': `${places[mine]}%` } as React.CSSProperties} />}
        {placed.map((r, i) => (
          <span key={r.member.person.id} className={r.mine ? 'club-pin club-pin--mine' : 'club-pin'} style={{ left: `${places[i]}%` }}>
            <Face person={r.member.person} size={32} />
          </span>
        ))}
      </div>
      <p className="club-track__ends" aria-hidden="true"><span>First page</span><span>The end</span></p>
    </>
  )
}

/** One book the club is reading: its date, my copy, and where everyone is. */
export function ReadingCard({ reading, members, me, copyTitle, alone, waiting, problem, onOpen, onEdit, onAdd, onChooseCopy, onShow }: {
  reading: Reading
  /** Those who joined. */
  members: ClubMember[]
  /** My id. */
  me: string
  /** The title of my linked copy, when this device has it. */
  copyTitle: string | undefined
  /** It is the only book being read: everyone's list starts open. */
  alone: boolean
  waiting: boolean
  /** Why linking my copy failed. */
  problem: string | null
  /** Shows the book's details. */
  onOpen: () => void
  /** Null for a member who isn't the organiser. */
  onEdit: (() => void) | null
  onAdd: () => void
  onChooseCopy: () => void
  onShow: (show: boolean) => void
}) {
  const [asked, setAsked] = useState<boolean | null>(null)
  const open = asked ?? alone
  const { book, finishBy, copy, excluded, shown } = reading
  const today = new Date()
  const readers = members
    .map((member): Reader => ({
      member, mine: member.person.id === me, name: member.person.id === me ? 'You' : member.person.displayName,
      progress: reading.progress[member.person.id] ?? { kind: 'unopened', percent: null },
    }))
    .sort((a, b) => Number(b.mine) - Number(a.mine))
  const waitingFor = notStartedText(readers.filter((r) => r.progress.kind === 'unopened' || r.progress.kind === 'not_started').map((r) => r.name), readers.length)
  const myCopy = copyText(book.title, copyTitle)
  return (
    <article className="club-card" aria-label={book.title}>
      <div className="club-card__book">
        <CommunityCover title={book.title} authors={book.authors} url={book.coverUrl} className="club-cover club-cover--large" />
        <div className="club-card__text">
          <h3><button type="button" className="club-open" onClick={onOpen}>{book.title}</button></h3>
          {book.authors && <p className="club-soft">{book.authors}</p>}
          <div className="club-due">
            <Icon name="calendar" />
            <p>
              <strong>{finishBy === null ? NO_DATE : finishText(finishBy, today)}</strong>
              <span className="club-soft">{finishBy === null ? startedText(reading.startedAt, today) : daysLeftText(finishBy, today)}</span>
            </p>
          </div>
          {copy !== null && (
            <div className="club-copy">
              {myCopy && <p>{myCopy}</p>}
              <button type="button" className="club-link" disabled={waiting} onClick={onChooseCopy}>Change copy</button>
            </div>
          )}
        </div>
      </div>
      {copy === null && (
        <div className="club-note">
          <p>{NO_COPY}</p>
          <span className="club-pair">
            <button type="button" className="primary" disabled={waiting} onClick={onAdd}>Add to my library</button>
            <button type="button" disabled={waiting} onClick={onChooseCopy}>Choose my copy</button>
          </span>
        </div>
      )}
      {excluded && (
        <div className="club-note">
          {!shown && <p>{PRIVATE_BOOK}</p>}
          <button type="button" className="club-link" disabled={waiting} onClick={() => onShow(!shown)}>{shown ? 'Hide my progress' : 'Show my progress'}</button>
        </div>
      )}
      {problem && <p className="error club-card__problem" role="alert">{problem}</p>}
      <div className="club-where">
        <h4>Where everyone is</h4>
        <Track readers={readers} />
        {open ? (
          <ul className="club-readers">
            {readers.map((r) => (
              <li key={r.member.person.id}>
                <Face person={r.member.person} size={28} />
                <span className="club-readers__name">{r.name}</span>
                <span className="club-readers__text">{progressText(r.progress)}</span>
              </li>
            ))}
          </ul>
        ) : waitingFor && <p className="club-soft club-where__waiting">{waitingFor}</p>}
      </div>
      <div className="club-card__foot">
        <button type="button" aria-expanded={open} onClick={() => setAsked(!open)}><Icon name="people" />{open ? 'Hide list' : 'Show everyone'}</button>
        {onEdit && <button type="button" disabled={waiting} onClick={onEdit}><Icon name="pen" />Edit reading</button>}
      </div>
    </article>
  )
}
