import { useEffect } from 'react'
import { createPortal } from 'react-dom'
import { defaultLookup, type Lookup } from '../add/lookup'
import { releasesClient, type ReleasesClient } from '../releases/releasesClient'
import { undoStatus } from '../book/undoStatus'
import { useStatusMove } from '../book/useStatusMove'
import type { LibraryStore } from '../sync/store'
import { useToast } from '../ui/toastContext'
import { SearchBox } from './SearchBox'

type Props = {
  store: LibraryStore
  /** The search's words while it is open ('' for none yet), or null. */
  search: string | null
  onSearch: (query: string | null) => void
  onOpen: (id: string) => void
  onOpenShelf?: (shelfId: string) => void
  /** "Set a goal", from "Finished!". */
  onSetGoal?: () => void
  /** "Add it yourself", with the ISBN typed, if any. */
  onAddYourself: (isbn: string | null) => void
  /** On a phone: the icon alone (there is no Ctrl K there). */
  compact?: boolean
  lookup?: Lookup
  releases?: ReleasesClient
}

const isMac = () => typeof navigator !== 'undefined' && /Mac|iPhone|iPad/.test(navigator.platform)

/** The Search button in the app bar (with its Ctrl K) and the search it opens. */
export function JumpBox({ store, search, onSearch, onOpen, onOpenShelf = () => {}, onSetGoal, onAddYourself, compact = false, lookup = defaultLookup, releases = releasesClient() }: Props) {
  const open = search !== null
  useEffect(() => {
    if (open) return
    const onKey = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && !e.altKey && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        onSearch('')
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [open, onSearch])

  const close = () => onSearch(null)
  // Here, as the search is closed by then.
  const toast = useToast()
  const { move, dialogs } = useStatusMove(store, onSetGoal)
  const hint = isMac() ? '⌘ K' : 'Ctrl K'

  return (
    <>
      <button type="button" className={compact ? 'jump-hint jump-hint--icon quiet' : 'jump-hint quiet'} aria-label="Search for a book" onClick={() => onSearch('')}>
        <svg viewBox="0 0 24 24" width={compact ? 22 : 18} height={compact ? 22 : 18} fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" aria-hidden="true" focusable="false">
          <circle cx="10.5" cy="10.5" r="6" />
          <path d="m15 15 5 5" />
        </svg>
        {!compact && (
          <>
            <span>Search</span>
            <kbd>{hint}</kbd>
          </>
        )}
      </button>
      {dialogs}
      {/* On the page itself: in the bar, its blur kept the dimmed background to the bar's own height (Classic). */}
      {open && createPortal(
        <SearchBox
          store={store}
          lookup={lookup}
          releases={releases}
          initialQuery={search}
          compact={compact}
          onOpen={(id) => {
            close()
            onOpen(id)
          }}
          onOpenShelf={(shelfId) => {
            close()
            onOpenShelf(shelfId)
          }}
          onFinish={(book) =>
            move([book], 'READ', (b, change) => {
              store.edit('books', b.id, change)
              toast.show('Marked as Read', { label: 'Undo', run: () => undoStatus(store, b, change) })
            })
          }
          onAddYourself={(isbn) => {
            close()
            onAddYourself(isbn)
          }}
          onClose={close}
        />,
        document.body,
      )}
    </>
  )
}
