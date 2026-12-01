import { useRef, useState } from 'react'
import { Dialog } from '../community/ui'
import { BOOK_LIMITS } from '../sync/limits'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { DateField } from './DateField'
import { lentText } from './lentText'

/** Who has the book: "Lent to Ana since ..." with Returned, or a Lend button when it is at home (as in the app). */
export function LoanSection({ store, book, now = Date.now }: { store: LibraryStore; book: Book; now?: () => number }) {
  const [lending, setLending] = useState(false)
  const person = book.lentTo
  if (book.status === 'WISHLIST' && person === null) return null
  return (
    <section className="book-section loan" aria-label="Lending">
      {person !== null ? (
        <>
          <h2>Lent out</h2>
          <div className="loan__out">
            <p>{lentText(person, book.lentOn)}</p>
            <button type="button" onClick={() => store.edit('books', book.id, { lent_to: null, lent_on: null })}>Returned</button>
          </div>
        </>
      ) : (
        <button type="button" onClick={() => setLending(true)}>Lend this book</button>
      )}
      {lending && (
        <LendDialog
          today={now()}
          onLend={(to, on) => {
            store.edit('books', book.id, { lent_to: to, lent_on: on })
            setLending(false)
          }}
          onClose={() => setLending(false)}
        />
      )}
    </section>
  )
}

function LendDialog({ today, onLend, onClose }: { today: number; onLend: (person: string, day: number) => void; onClose: () => void }) {
  const [person, setPerson] = useState('')
  const [day, setDay] = useState(today)
  // What the day box saved last, read as the form is sent: Enter in it saves and sends at once.
  const chosen = useRef(today)
  const typo = useRef(false)
  const name = person.trim().slice(0, BOOK_LIMITS.lent_to)
  return (
    <Dialog title="Lend this book" onClose={onClose}>
      <form
        onSubmit={(e) => {
          e.preventDefault()
          // The day box saves when it is left.
          if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
          // A day that isn't one doesn't lend: the box says so and shows the day it went back to.
          const wrong = typo.current
          typo.current = false
          if (name !== '' && !wrong) onLend(name, chosen.current)
        }}
      >
        <label className="dialog__field">
          Lent to
          <input value={person} maxLength={BOOK_LIMITS.lent_to} onChange={(e) => setPerson(e.target.value)} />
        </label>
        <DateField
          label="On"
          value={day}
          onTypo={() => {
            typo.current = true
          }}
          onCommit={(next) => {
            // A loan has a day: emptied, it stays as it was.
            if (next === null) return false
            chosen.current = next
            setDay(next)
            return true
          }}
        />
        <div className="dialog__actions">
          <button type="button" className="quiet" onClick={onClose}>Cancel</button>
          <button type="submit" className="primary" disabled={name === ''}>Lend</button>
        </div>
      </form>
    </Dialog>
  )
}
