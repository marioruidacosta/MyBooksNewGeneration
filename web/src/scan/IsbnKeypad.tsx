import { useState } from 'react'
import { normalizeIsbn } from '../add/lookup'
import { Dialog } from '../community/ui'
import { fromText, grouped, press, verdict, type Keypad, type KeypadKey } from './keypad'

const ROWS: KeypadKey[][] = [['1', '2', '3'], ['4', '5', '6'], ['7', '8', '9'], ['X', '0', 'back']]

/**
 * "Enter ISBN manually": a keypad drawn by the page (the iPhone's number pad has no X and no prefix keys). 978- and
 * 979- fill the start in one tap; Look up only once the check digit is right, handing over the ISBN as 13 digits.
 */
export function IsbnKeypad({ onLookUp, onClose }: { onLookUp: (isbn13: string) => void; onClose: () => void }) {
  const [pad, setPad] = useState<Keypad>({ digits: '' })
  const state = verdict(pad)
  const tap = (key: KeypadKey) => setPad((p) => press(p, key))
  const lookUp = () => {
    const isbn13 = normalizeIsbn(pad.digits)
    if (state !== 'right' || !isbn13) return
    onLookUp(isbn13)
    onClose()
  }
  return (
    <Dialog title="Enter ISBN" onClose={onClose}>
      <div className="isbn-pad">
        <p className="isbn-pad__number">
          {/* A box to paste into (hold, then Paste); the page's keys type, so a phone's own keyboard stays down. */}
          <input
            aria-label="ISBN"
            inputMode="none"
            autoComplete="off"
            spellCheck={false}
            value={grouped(pad)}
            onChange={(e) => setPad(fromText(e.target.value))}
            onKeyDown={(e) => {
              if (e.key === 'Enter') lookUp()
            }}
          />
          {state === 'right' && <span className="isbn-pad__ok" aria-label="The check digit is right">✓</span>}
        </p>
        {state === 'wrong' && (
          <p className="error" role="alert">
            The last digit doesn&apos;t match. Check the number.
          </p>
        )}
        <div className="isbn-pad__prefixes">
          <button type="button" onClick={() => tap({ prefix: '978' })}>978-</button>
          <button type="button" onClick={() => tap({ prefix: '979' })}>979-</button>
        </div>
        <div className="isbn-pad__keys">
          {ROWS.flat().map((key) =>
            key === 'back' ? (
              <button key="back" type="button" aria-label="Delete last digit" onClick={() => tap('back')}>⌫</button>
            ) : (
              <button key={String(key)} type="button" onClick={() => tap(key)}>{String(key)}</button>
            ),
          )}
        </div>
        <div className="dialog__actions">
          <button type="button" className="quiet" onClick={onClose}>Cancel</button>
          <button type="button" className="primary" disabled={state !== 'right'} onClick={lookUp}>Look up</button>
        </div>
      </div>
    </Dialog>
  )
}
