import { STATUS_LABELS } from '../library/filters'
import type { Status } from '../sync/model'

/** What to do with a new book found by a scan: To read, To buy or Skip (onto a shelf: Add or Skip). */
export function ScanChoices({ onShelf, onAdd, onSkip }: { onShelf: boolean; onAdd: (status: Status) => void; onSkip: () => void }) {
  return (
    <span className="scan-choice" role="group" aria-label="Add to">
      <button type="button" className="primary" onClick={() => onAdd('TO_READ')}>{onShelf ? 'Add' : STATUS_LABELS.TO_READ}</button>
      {!onShelf && <button type="button" onClick={() => onAdd('WISHLIST')}>{STATUS_LABELS.WISHLIST}</button>}
      <button type="button" className="quiet" onClick={onSkip}>Skip</button>
    </span>
  )
}
