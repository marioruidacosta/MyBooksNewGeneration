import type { Found } from '../add/lookup'
import { Dialog } from '../community/ui'
import { ReleaseCover } from '../releases/ReleaseCover'
import type { Status } from '../sync/model'
import { ScanChoices } from './ScanChoices'

type Props = {
  book: Found
  onShelf: boolean
  onAdd: (status: Status) => void
  onSkip: () => void
  /** Closed without a choice: the book keeps waiting in the list. */
  onClose: () => void
}

/** A new book found by a scan, to look at before choosing what to do with it: label and value, only what is known. */
export function FoundDialog({ book, onShelf, onAdd, onSkip, onClose }: Props) {
  const facts: [string, string | number | null | undefined][] = [
    ['Publisher', book.publisher],
    ['Edition', book.edition],
    ['Translated by', book.translator],
    ['Published', book.year],
    ['Pages', book.pages],
    ['ISBN', book.isbn],
  ]
  return (
    <Dialog title={book.title} onClose={onClose}>
      <div className="release-details">
        <ReleaseCover book={{ title: book.title, authors: book.authors, cover: book.coverUrl }} className="release__cover--large" />
        <div className="release__text">
          {book.authors.length > 0 && <span>{book.authors.join(', ')}</span>}
          <dl className="release-facts" aria-label="Details">
            {facts.filter(([, value]) => value).map(([label, value]) => (
              <div key={label}>
                <dt>{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </div>
      {book.description && <p className="release-description">{book.description}</p>}
      <div className="scan-details__foot">
        <ScanChoices onShelf={onShelf} onAdd={onAdd} onSkip={onSkip} />
        <button type="button" onClick={onClose}>Close</button>
      </div>
    </Dialog>
  )
}
