import { useEffect, useRef, useState } from 'react'
import type { Book } from '../sync/model'

export type AddStatus = 'TO_READ' | 'WISHLIST'

/** When Undo leaves the book: it is the person's by now. */
export const KEPT_SINCE_CHANGED = 'It was changed since, so it stays in your library.'

type Props = {
  /** The library's copy, when it has one. */
  owned: Book | undefined
  /** A book of the library with this title and author: another edition, or another volume. */
  alike: Book | undefined
  /** The id of the text that names the book, where several are listed. */
  describedBy?: string
  onAdd: (status: AddStatus) => void
  onOpen: (id: string) => void
  onUndo?: () => void
}

/** To read / To buy, or where the book already is. The focus stays here when the buttons change. */
export function ReleaseActions({ owned, alike, describedBy, onAdd, onOpen, onUndo }: Props) {
  const box = useRef<HTMLDivElement>(null)
  const pressed = useRef(false)
  const [, setPresses] = useState(0)
  useEffect(() => {
    if (!pressed.current) return
    pressed.current = false
    if (!box.current?.contains(document.activeElement)) box.current?.querySelector('button')?.focus()
  })
  const press = (run: () => void) => {
    pressed.current = true
    setPresses((n) => n + 1)
    run()
  }
  const known = owned ?? alike
  return (
    <div className="release__actions" ref={box}>
      {known && (
        <p className="release__known">
          <span>{owned ? 'Already in your library' : 'You have this book in another edition'}</span>
          <button type="button" aria-describedby={describedBy} onClick={() => onOpen(known.id)}>Open</button>
          {owned && onUndo && <button type="button" onClick={() => press(onUndo)}>Undo</button>}
        </p>
      )}
      {!owned && (
        <p className="release__add">
          <button type="button" className="primary" aria-describedby={describedBy} onClick={() => press(() => onAdd('TO_READ'))}>To read</button>
          <button type="button" aria-describedby={describedBy} onClick={() => press(() => onAdd('WISHLIST'))}>To buy</button>
        </p>
      )}
    </div>
  )
}
