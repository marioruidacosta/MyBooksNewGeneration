import { useEffect, useMemo, useRef, useState, useSyncExternalStore, type MouseEvent } from 'react'
import { BookPicker } from '../clubs/BookPicker'
import { Icon } from '../clubs/ClubUi'
import { Dialog } from '../community/ui'
import { CoverImage } from '../covers/CoverImage'
import type { Book } from '../sync/model'
import type { LibraryStore } from '../sync/store'
import { ideasFromShelves } from './ideas'
import { addToUpNext, moveInUpNext, removeFromUpNext, UP_NEXT, UP_NEXT_PLACES, upNextBooks } from './list'

type Open = { sheet: 'book'; id: string } | { sheet: 'edit' } | { sheet: 'choose'; from: 'home' | 'edit' }

/** "Jane Austen, 474 pages". */
const about = (b: Book) => [b.authors, b.pageCount !== null && b.pageCount > 0 ? `${String(b.pageCount)} pages` : ''].filter((s) => s !== '').join(', ')

/**
 * Under Reading now: the five books to read next, chosen and ordered by hand, and up to three ideas for them from To
 * read, each with its reason.
 */
export function UpNext({ store, onOpen, onStart }: {
  store: LibraryStore
  onOpen: (id: string) => void
  /** Moves a book to Reading. */
  onStart: (book: Book) => void
}) {
  const books = useSyncExternalStore(store.subscribe, () => store.books())
  const stored = useSyncExternalStore(store.subscribe, () => store.pref(UP_NEXT))
  const chosen = useMemo(() => upNextBooks({ books: () => books, pref: () => stored }), [books, stored])
  const ids = chosen.map((b) => b.id)
  const free = UP_NEXT_PLACES - chosen.length
  const canChoose = free > 0 && books.some((b) => b.status === 'TO_READ' && !b.deleted && !ids.includes(b.id))
  const ideas = useMemo(() => (canChoose ? ideasFromShelves(books, chosen.map((b) => b.id), Date.now()) : []), [books, chosen, canChoose])
  const [open, setOpen] = useState<Open | null>(null)
  const close = () => setOpen(null)
  if (chosen.length === 0 && !canChoose) return null

  const tapped = open?.sheet === 'book' ? chosen.find((b) => b.id === open.id) : undefined
  return (
    <>
      <section className="shelf up-next" aria-labelledby="up-next-title">
        <div className="up-next__head">
          <h2 id="up-next-title">Up next</h2>
          {chosen.length > 0 && <button type="button" className="club-link" onClick={() => setOpen({ sheet: 'edit' })}>Edit</button>}
        </div>
        <ul className="up-next__row">
          {chosen.map((b) => (
            <li key={b.id}>
              <button type="button" className="up-next__book" aria-label={b.title} onClick={() => setOpen({ sheet: 'book', id: b.id })}>
                <CoverImage book={b} className="up-next__cover" />
              </button>
            </li>
          ))}
          {canChoose && Array.from({ length: free }, (_, i) => (
            <li key={`free ${String(i)}`}>
              <button
                type="button"
                className="up-next__free"
                aria-label={`Choose a book for place ${String(chosen.length + i + 1)}`}
                onClick={() => setOpen({ sheet: 'choose', from: 'home' })}
              >
                <Icon name="plus" />
              </button>
            </li>
          ))}
        </ul>
      </section>
      {ideas.length > 0 && (
        <section className="shelf shelf-ideas" aria-labelledby="shelf-ideas-title">
          <h2 id="shelf-ideas-title">Ideas from your shelves</h2>
          <ul>
            {ideas.map(({ book, reason }) => (
              <li key={book.id}>
                <CoverImage book={book} className="shelf-ideas__cover" />
                <div className="shelf-ideas__text">
                  <a
                    href={`${import.meta.env.BASE_URL}book/${book.id}`}
                    onClick={(e: MouseEvent) => {
                      if (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
                      e.preventDefault()
                      onOpen(book.id)
                    }}
                  >
                    {book.title}
                  </a>
                  <span>{reason}</span>
                </div>
                <button type="button" aria-label={`Add ${book.title} to Up next`} onClick={() => addToUpNext(store, book.id)}>Add</button>
              </li>
            ))}
          </ul>
        </section>
      )}
      {tapped && (
        <Dialog
          title={tapped.title}
          onClose={close}
          sheet
          head={(title) => (
            <div className="club-sheet-book up-next-sheet">
              <CoverImage book={tapped} className="community-cover club-cover club-cover--sheet" />
              <div>
                {title}
                {about(tapped) !== '' && <p className="club-soft">{about(tapped)}</p>}
              </div>
            </div>
          )}
        >
          <button type="button" className="primary club-details__start" onClick={() => {
            close()
            onStart(tapped)
          }}>Start reading</button>
          <div className="club-options">
            <button type="button" onClick={() => {
              close()
              onOpen(tapped.id)
            }}><strong>Open the book&apos;s page</strong></button>
            <button type="button" onClick={() => {
              close()
              removeFromUpNext(store, tapped.id)
            }}><strong>Remove from Up next</strong></button>
          </div>
        </Dialog>
      )}
      {open?.sheet === 'edit' && (
        <EditUpNext store={store} chosen={chosen} onChoose={canChoose ? () => setOpen({ sheet: 'choose', from: 'edit' }) : undefined} onClose={close} />
      )}
      {open?.sheet === 'choose' && (() => {
        const back = () => setOpen(open.from === 'edit' ? { sheet: 'edit' } : null)
        return (
          <Dialog key="choose" title="Choose from To read" onClose={back} sheet>
            <BookPicker
              store={store}
              only={(b) => b.status === 'TO_READ' && !ids.includes(b.id)}
              none="Nothing left in To read."
              onPick={(_book, id) => {
                if (id !== null) addToUpNext(store, id)
                back()
              }}
            />
            <div className="dialog__actions"><button type="button" onClick={back}>Cancel</button></div>
          </Dialog>
        )
      })()}
    </>
  )
}

/** The order, by hand. The buttons work by keyboard too, so a book that moved keeps the focus. */
function EditUpNext({ store, chosen, onChoose, onClose }: {
  store: LibraryStore
  chosen: Book[]
  /** Chooses another book; left out when no place is free, or nothing is left in To read. */
  onChoose?: () => void
  onClose: () => void
}) {
  const list = useRef<HTMLUListElement>(null)
  const done = useRef<HTMLButtonElement>(null)
  /** The buttons that take the focus once the list has changed: the first that can. */
  const focus = useRef<string[]>([])
  const [said, setSaid] = useState('')
  useEffect(() => {
    if (focus.current.length === 0) return
    const buttons = [...(list.current?.querySelectorAll<HTMLButtonElement>('button') ?? [])]
    const next = focus.current.map((key) => buttons.find((b) => b.dataset.key === key)).find((b) => b && !b.disabled)
    focus.current = []
    ;(next ?? done.current)?.focus()
  }, [chosen])

  const move = (b: Book, at: number, by: -1 | 1) => {
    focus.current = by < 0 ? [`up ${b.id}`, `down ${b.id}`] : [`down ${b.id}`, `up ${b.id}`]
    setSaid(`${b.title} is now ${String(at + by + 1)} of ${String(chosen.length)}.`)
    moveInUpNext(store, b.id, by)
  }
  const remove = (b: Book, at: number) => {
    const near = chosen[at + 1] ?? chosen[at - 1]
    focus.current = [near ? `remove ${near.id}` : 'none']
    setSaid(`${b.title} removed.`)
    removeFromUpNext(store, b.id)
  }
  return (
    <Dialog key="edit" title="Up next" onClose={onClose} sheet>
      <p className="up-next-edit__count">{`${String(chosen.length)} of ${String(UP_NEXT_PLACES)} books`}</p>
      <p className="visually-hidden" role="status">{said}</p>
      <ul className="up-next-edit" ref={list}>
        {chosen.map((b, at) => (
          <li key={b.id}>
            <CoverImage book={b} className="shelf-ideas__cover" />
            <span>{b.title}</span>
            <button type="button" className="club-icon-button" data-key={`up ${b.id}`} aria-label={`Move ${b.title} up`} disabled={at === 0} onClick={() => move(b, at, -1)}>
              <Icon name="up" />
            </button>
            <button type="button" className="club-icon-button" data-key={`down ${b.id}`} aria-label={`Move ${b.title} down`} disabled={at === chosen.length - 1} onClick={() => move(b, at, 1)}>
              <Icon name="down" />
            </button>
            <button type="button" className="club-icon-button" data-key={`remove ${b.id}`} aria-label={`Remove ${b.title}`} onClick={() => remove(b, at)}>
              <Icon name="close" />
            </button>
          </li>
        ))}
      </ul>
      {onChoose && (
        <button type="button" className="club-invite" onClick={onChoose}><span><Icon name="plus" /></span>Choose from To read</button>
      )}
      <div className="dialog__actions"><button ref={done} type="button" className="primary" onClick={onClose}>Done</button></div>
    </Dialog>
  )
}
