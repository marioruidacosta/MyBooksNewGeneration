import { ADD_TO } from '../add/addBook'
import { STATUS_LABELS } from '../library/filters'
import type { Status } from '../sync/model'

/** What to do with a new book found by a scan, as the app: To read, To buy, Read or Skip. Onto a shelf it's in your hands, so not To buy. */
export function ScanChoices({ onShelf, onAdd, onSkip }: { onShelf: boolean; onAdd: (status: Status) => void; onSkip: () => void }) {
  return (
    <span className="scan-choice" role="group" aria-label="Add to">
      {ADD_TO.filter((status) => !onShelf || status !== 'WISHLIST').map((status, i) => (
        <button key={status} type="button" className={i === 0 ? 'primary' : undefined} onClick={() => onAdd(status)}>
          {STATUS_LABELS[status]}
        </button>
      ))}
      <button type="button" className="quiet" onClick={onSkip}>Skip</button>
    </span>
  )
}
