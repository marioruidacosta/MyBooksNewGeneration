import { useEffect, useId, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import type { Person } from '../community/model'
import { Avatar } from '../community/ui'

const THUMB = 'M7.5 11v9H4.3a.8.8 0 0 1-.8-.8v-7.4a.8.8 0 0 1 .8-.8zM7.5 11l4-7.5c1.5 0 2.5 1 2.5 2.5V9.5h4.7a1.8 1.8 0 0 1 1.8 2.1l-1.2 7a1.8 1.8 0 0 1-1.8 1.4h-10'
const ICONS = {
  back: 'M19 12H5M11 6l-6 6 6 6',
  calendar: 'M6 5.5h12a2 2 0 0 1 2 2V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7.5a2 2 0 0 1 2-2zM4 10h16M8.5 3.5v4M15.5 3.5v4',
  pen: 'M5 19l1-4L16.5 4.5a1.8 1.8 0 0 1 3 3L9 18z',
  bin: 'M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13',
  check: 'M4.5 12.5l5 5 10-11',
  plus: 'M12 5v14M5 12h14',
  people: 'M9 12a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 19.5c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5M16 5.2a3.5 3.5 0 0 1 0 6.6M18 14.3c2.2.7 3.5 2.5 3.5 5.2',
  undo: 'M9 6L4.5 10.5 9 15M4.5 10.5H15a4.5 4.5 0 0 1 0 9h-3',
  close: 'M6 6l12 12M18 6L6 18',
  forward: 'M9 5l7 7-7 7',
  up: 'M12 19V5M6 11l6-6 6 6',
  down: 'M12 5v14M6 13l6 6 6-6',
  like: THUMB,
  dislike: THUMB,
  book: 'M5 5.5A2 2 0 0 1 7 3.5h12v14H7a2 2 0 0 0-2 2zM5 19.5a2 2 0 0 0 2 1h12v-3',
}

export function Icon({ name }: { name: keyof typeof ICONS }) {
  return <svg className="club-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d={ICONS[name]} transform={name === 'dislike' ? 'rotate(180 12 12)' : undefined} /></svg>
}

/** Colours for the pictures of people without a photo, so that they can be told apart on a line. ClubFaces.kt has the same. */
const TINTS = ['#8b4a3b', '#33506b', '#2f5d50', '#5b4a6e', '#7a5c2e', '#6e4b5a']

/** Someone's colour: always the same one, on every device. */
export const tintOf = (id: string): string => TINTS[[...id].reduce((sum, c) => sum + c.charCodeAt(0), 0) % TINTS.length]

/** Someone's picture in a club. */
export function Face({ person, size }: { person: Person; size: number }) {
  return <span className="club-face" style={{ '--tint': tintOf(person.id) } as CSSProperties}><Avatar person={person} size={size} /></span>
}

const MAX_FACES = 5

/** The first members, one over the other. The number of members is said beside them. */
export function Faces({ people }: { people: Person[] }) {
  return <span className="club-faces" aria-hidden="true">{people.slice(0, MAX_FACES).map((p) => <Face key={p.id} person={p} size={28} />)}</span>
}

export type MenuItem = { label: string; danger?: boolean; onClick: () => void }

/** A ⋮ button with a small panel of choices. It closes on a choice, on Escape, on a click elsewhere and when Tab leaves it. */
export function MoreMenu({ label, items, disabled }: { label: string; items: MenuItem[]; disabled: boolean }) {
  const [open, setOpen] = useState(false)
  const panelId = useId()
  const root = useRef<HTMLSpanElement>(null)
  const button = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      setOpen(false)
      button.current?.focus()
    }
    const onDown = (e: PointerEvent) => {
      if (!root.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('keydown', onKey)
    document.addEventListener('pointerdown', onDown)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('pointerdown', onDown)
    }
  }, [open])

  return (
    <span
      className="club-menu"
      ref={root}
      onBlur={(e) => {
        if (open && e.relatedTarget && !e.currentTarget.contains(e.relatedTarget as Node)) setOpen(false)
      }}
    >
      <button
        ref={button} type="button" className="club-icon-button" aria-label={label} aria-expanded={open} aria-controls={open ? panelId : undefined}
        disabled={disabled} onClick={() => setOpen((o) => !o)}
      >
        <svg className="club-icon club-icon--dots" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d="M12 5.2v.01M12 12v.01M12 18.8v.01" /></svg>
      </button>
      {open && (
        <span id={panelId} className="club-menu__panel" role="group" aria-label={label}>
          {items.map((item) => (
            <button
              key={item.label} type="button" className={item.danger ? 'club-menu__item club-menu__item--danger' : 'club-menu__item'}
              onClick={() => {
                // The dialog this may open gives the focus back to where it was.
                button.current?.focus()
                setOpen(false)
                item.onClick()
              }}
            >
              {item.label}
            </button>
          ))}
        </span>
      )}
    </span>
  )
}

/** A section with its heading; [name] makes its id. */
export function Section({ name, title, children }: { name: string; title: string; children: ReactNode }) {
  return (
    <section className="club-section" aria-labelledby={`club-${name}`}>
      <h2 id={`club-${name}`}>{title}</h2>
      {children}
    </section>
  )
}
