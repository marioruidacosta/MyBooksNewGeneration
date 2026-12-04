import { OWL_READING_SVG, svgUrl } from './owl'

/** The reading owl, Libravio's mascot, above an empty screen's words. Decoration only: screen readers skip it. */
export function Mascot() {
  return <img className="mascot" src={svgUrl(OWL_READING_SVG)} alt="" width={96} height={96} />
}
