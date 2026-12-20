import { useEffect, useId, useRef } from 'react'
import type { ReactNode } from 'react'

interface ConfirmDialogProps {
  title: string
  body: ReactNode
  confirmLabel: string
  /** A filled red Confirm, for actions that cannot be undone. */
  danger?: boolean
  /** Confirm is disabled while another call runs, so a tap is never dropped silently. */
  busy?: boolean
  onCancel: () => void
  onConfirm: () => void
}

/**
 * The one confirm dialog of the app. On open it moves focus to Cancel; Escape cancels; Tab stays inside; on close
 * focus goes back to what had it before (the button that opened it), when that is still on the page.
 */
export function ConfirmDialog({ title, body, confirmLabel, danger = false, busy = false, onCancel, onConfirm }: ConfirmDialogProps) {
  const id = useId()
  const dialog = useRef<HTMLDivElement>(null)
  const cancel = useRef<HTMLButtonElement>(null)
  const onCancelRef = useRef(onCancel)
  onCancelRef.current = onCancel

  useEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    cancel.current?.focus()

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.preventDefault()
        onCancelRef.current()
        return
      }
      if (e.key !== 'Tab' || !dialog.current) return
      const focusable = Array.from(dialog.current.querySelectorAll<HTMLElement>('button:not([disabled])'))
      if (focusable.length === 0) return
      const first = focusable[0]
      const last = focusable[focusable.length - 1]
      const inside = dialog.current.contains(document.activeElement)
      if (e.shiftKey && (!inside || document.activeElement === first)) {
        e.preventDefault()
        last.focus()
      } else if (!e.shiftKey && (!inside || document.activeElement === last)) {
        e.preventDefault()
        first.focus()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      if (opener?.isConnected) opener.focus()
    }
  }, [])

  return (
    <div className="scrim">
      <div ref={dialog} role="dialog" aria-modal="true" aria-labelledby={`${id}-title`} aria-describedby={`${id}-body`} className="dialog">
        <h2 id={`${id}-title`}>{title}</h2>
        <div id={`${id}-body`}>{typeof body === 'string' ? <p>{body}</p> : body}</div>
        <div className="row">
          <button ref={cancel} type="button" className="btn btn-outline" onClick={onCancel}>
            Cancel
          </button>
          <button type="button" className={danger ? 'btn btn-danger' : 'btn'} disabled={busy} onClick={onConfirm}>
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  )
}
