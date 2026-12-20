import { dot, segments } from '../../core/glyphGeometry'

const DOTS = [0, 1, 2, 3, 4, 5, 6, 7, 8]

/** One alien glyph: faint dots, then its segments on the 3 x 3 grid (like GlyphView). Decorative; the words next to it carry the meaning. */
export function Glyph({ glyph, size, color = 'currentColor' }: { glyph: number; size: number; color?: string }) {
  return (
    <svg width={size} height={size} viewBox="-0.3 -0.3 2.6 2.6" aria-hidden="true" focusable="false" className="glyph">
      {DOTS.map((i) => {
        const [cx, cy] = dot(i)
        return <circle key={`dot-${i}`} cx={cx} cy={cy} r={0.13} fill={color} fillOpacity={0.25} />
      })}
      {segments(glyph).map(([a, b]) => {
        const [x1, y1] = dot(a)
        const [x2, y2] = dot(b)
        return <line key={`${a}-${b}`} x1={x1} y1={y1} x2={x2} y2={y2} stroke={color} strokeWidth={0.22} strokeLinecap="round" />
      })}
    </svg>
  )
}
