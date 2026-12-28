import { useSyncExternalStore } from 'react'
import { ADD_TO } from '../add/addBook'
import { STATUS_LABELS } from '../library/filters'
import type { ScanSession } from './session'

/**
 * Under the camera, for a pile of books: what each new book is added as, or Ask me (each waits for its own choice, as it
 * is every time the scanner opens). Onto a shelf the books are in your hands, so not To buy.
 */
export function PileChoice({ session }: { session: ScanSession }) {
  const pile = useSyncExternalStore((fn) => session.subscribe(fn), () => session.pile())
  const added = pile === null ? 0 : session.addedAs(pile)
  const how = pile === 'READ' ? 'Read, without a finish date' : pile && STATUS_LABELS[pile]
  return (
    <section className="scan-pile">
      <p id="scan-pile-label">Add everything I scan as</p>
      <div className="view-switch" role="group" aria-labelledby="scan-pile-label">
        {[null, ...ADD_TO.filter((status) => !session.ontoShelf || status !== 'WISHLIST')].map((status) => (
          <button key={status ?? 'ask'} type="button" aria-pressed={pile === status} onClick={() => session.setPile(status)}>
            {status === null ? 'Ask me' : STATUS_LABELS[status]}
          </button>
        ))}
      </div>
      <p role="status" className="hint">
        {pile !== null && (added === 0 ? `New books go straight to ${how ?? ''}` : <><strong>{added} added</strong> as {how}</>)}
      </p>
    </section>
  )
}
