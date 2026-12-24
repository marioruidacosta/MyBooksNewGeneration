import type { Occasion } from './occasion'
import { OwlPicture } from './OwlPicture'

/**
 * The reading owl, Libravio's mascot, above an empty screen's words; dressed for [occasion] when given (sign-in). It
 * turns a page and blinks, three times.
 */
export function Mascot({ occasion }: { occasion?: Occasion }) {
  return <OwlPicture kind="reading" occasion={occasion} size={96} className="mascot" move="page" />
}
