import { type Occasion, seasonalReadingOwlSvg } from './occasion'
import { OWL_READING_SVG, svgUrl } from './owl'

/**
 * The reading owl, Libravio's mascot, above an empty screen's words; dressed for [occasion] when given (sign-in).
 * Decoration only: screen readers skip it.
 */
export function Mascot({ occasion }: { occasion?: Occasion }) {
  const svg = occasion ? seasonalReadingOwlSvg(occasion) : OWL_READING_SVG
  return <img className="mascot" src={svgUrl(svg)} alt="" width={96} height={96} />
}
