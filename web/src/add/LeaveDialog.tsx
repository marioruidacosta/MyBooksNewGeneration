import { useEffect, useRef } from 'react'
import { useBlocker } from '@tanstack/react-router'
import { Dialog } from '../community/ui'

/** "Leave without saving?", when a form with something typed in it would close. */
export function LeaveDialog({ onLeave, onStay }: { onLeave: () => void; onStay: () => void }) {
  const stay = useRef<HTMLButtonElement>(null)
  // Enter keeps what was typed: the dialog would focus its first button, Leave.
  useEffect(() => stay.current?.focus(), [])
  return (
    <Dialog title="Leave without saving?" onClose={onStay}>
      <p>What was typed will be lost.</p>
      <div className="dialog__actions">
        <button type="button" onClick={onLeave}>Leave</button>
        <button ref={stay} type="button" className="primary" onClick={onStay}>Keep editing</button>
      </div>
    </Dialog>
  )
}

/**
 * Asks before any link, the browser's Back (a phone's back gesture) or closing the tab leaves the page, while [blocks]
 * says so. [onLeave] replaces following the link (over a scan: only the form closes).
 */
export function LeaveGuard({ blocks, onLeave }: { blocks: () => boolean; onLeave?: () => void }) {
  const blocker = useBlocker({ shouldBlockFn: blocks, enableBeforeUnload: blocks, withResolver: true })
  if (blocker.status !== 'blocked') return null
  return (
    <LeaveDialog
      onStay={blocker.reset}
      onLeave={() => {
        if (!onLeave) return blocker.proceed()
        blocker.reset()
        onLeave()
      }}
    />
  )
}
