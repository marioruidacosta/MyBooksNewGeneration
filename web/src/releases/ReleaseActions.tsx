import { useEffect, useRef } from 'react'
import { STATUS_LABELS } from '../library/filters'
import type { Book } from '../sync/model'

export type AddStatus = 'TO_READ' | 'WISHLIST'

type Props = {
  /** The library's copy, when it has one. */
  owned: Book | undefined
  onAdd: (status: AddStatus) => void
  onOpen: (id: string) => void
  onUndo?: () => void
}

/** To read / To buy, or where the book already is. The focus stays here when the buttons change. */
export function ReleaseActions({ owned, onAdd, onOpen, onUndo }: Props) {
  const box = useRef<HTMLDivElement>(null)
  const pressed = useRef(false)
  const id = owned?.id
  useEffect(() => {
    if (pressed.current) box.current?.querySelector('button')?.focus()
    pressed.current = false
  }, [id])
  const press = (run: () => void) => {
    pressed.current = true
    run()
  }
  return (
    <div className="release__actions" ref={box}>
      {owned ? (
        <>
          <span>{`In your library · ${STATUS_LABELS[owned.status]}`}</span>
          <button type="button" onClick={() => onOpen(owned.id)}>Open</button>
          {onUndo && <button type="button" onClick={() => press(onUndo)}>Undo</button>}
        </>
      ) : (
        <>
          <button type="button" className="primary" onClick={() => press(() => onAdd('TO_READ'))}>To read</button>
          <button type="button" onClick={() => press(() => onAdd('WISHLIST'))}>To buy</button>
        </>
      )}
    </div>
  )
}
