import { Dialog } from '../community/ui'

/** Progress reached the end of [title] (its last page, or 100%): "Finished? Mark as read", as the app asks. */
export function FinishDialog({ title, onFinish, onClose }: { title: string; onFinish: () => void; onClose: () => void }) {
  return (
    <Dialog title="Finished?" onClose={onClose}>
      <p>You&apos;re at the end of “{title}”. Mark it as read, finished today?</p>
      <div className="dialog__actions">
        <button type="button" className="quiet" onClick={onClose}>
          Not yet
        </button>
        <button
          type="button"
          className="primary"
          onClick={() => {
            onFinish()
            onClose()
          }}
        >
          Mark as read
        </button>
      </div>
    </Dialog>
  )
}
