import { coverColorCss } from '../covers/coverColor'
import { hitSlice, labelLines, ringEdges, rings, slicesOf, type Slice, type SunburstBy } from './libraryMap'
import { clearCanvas, countBooks, mapColours, SANS, SERIF, showTip, watchStage } from './mapCanvas'

const TURN = Math.PI * 2
const OPEN_MS = 420
/** The titles on the spines, as in the bookcase drawing. */
const CREAM = '#f7f1e6'

/** Draws the rings around [at] and says which slice was tapped. React only gives it its elements. */
export class SunburstStage {
  private width = 0
  private height = 0
  private frame = 0
  private from: number
  private to: number
  private readonly stops: (() => void)[] = []

  constructor(
    private at: Slice,
    private selected: Slice | null,
    private readonly by: SunburstBy,
    private readonly parts: { box: HTMLElement; canvas: HTMLCanvasElement; tip: HTMLElement },
    private readonly calm: boolean,
    onTap: (slice: Slice) => void,
  ) {
    this.from = at.start
    this.to = at.end
    const { box, tip } = parts
    const click = (e: MouseEvent) => {
      const slice = this.hit(e)
      if (slice) onTap(this.big(slice) ? slice : slice.up ?? slice)
    }
    const move = (e: PointerEvent) => {
      const r = box.getBoundingClientRect()
      const slice = e.pointerType === 'mouse' ? this.hit(e) : null
      showTip(tip, box, slice && this.tipOf(slice), e.clientX - r.left, e.clientY - r.top)
    }
    const leave = () => showTip(tip, box, null, 0, 0)
    box.addEventListener('click', click)
    box.addEventListener('pointermove', move)
    box.addEventListener('pointerleave', leave)
    this.stops.push(() => {
      box.removeEventListener('click', click)
      box.removeEventListener('pointermove', move)
      box.removeEventListener('pointerleave', leave)
    }, watchStage(box, () => {
      this.measure()
      this.draw()
    }))
    this.measure()
    this.draw()
  }

  stop() {
    cancelAnimationFrame(this.frame)
    for (const s of this.stops) s()
  }

  show(at: Slice, selected: Slice | null) {
    const moved = at !== this.at
    this.at = at
    this.selected = selected
    if (!moved) {
      this.draw()
      return
    }
    cancelAnimationFrame(this.frame)
    const [from, to, start] = [this.from, this.to, performance.now()]
    const step = (now: number) => {
      const t = this.calm ? 1 : Math.min(1, Math.max(0, (now - start) / OPEN_MS))
      const eased = 1 - (1 - t) ** 3
      this.from = from + (at.start - from) * eased
      this.to = to + (at.end - to) * eased
      this.draw()
      if (t < 1) this.frame = requestAnimationFrame(step)
    }
    step(start)
  }

  private get radius() {
    return Math.max(0, Math.min(this.width, this.height) / 2 - 8)
  }

  private measure() {
    this.width = this.parts.box.clientWidth
    this.height = this.parts.box.clientHeight
  }

  private hit(e: MouseEvent): Slice | null {
    const r = this.parts.box.getBoundingClientRect()
    return hitSlice(this.at, this.by, this.radius, e.clientX - r.left - this.width / 2, e.clientY - r.top - this.height / 2)
  }

  /** Whether a book's slice is wide enough to be meant by a tap; otherwise the tap opens what holds it. */
  private big(s: Slice): boolean {
    if (!s.placed || s.up === this.at) return true
    return ((s.end - s.start) / (this.at.end - this.at.start)) * TURN * this.radius >= 9
  }

  private tipOf(s: Slice): string {
    if (s === this.at) return s.up ? `Back to ${s.up.say}` : s.say
    return s.placed ? [s.name, s.placed.book.authors].filter((t) => t !== '').join(' · ') : `${s.say} · ${countBooks(s.count)}`
  }

  private draw() {
    const x = clearCanvas(this.parts.canvas, this.width, this.height)
    if (!x) return
    const c = mapColours(this.parts.box)
    const radius = this.radius
    const edges = ringEdges(this.at, this.by, radius)
    x.translate(this.width / 2, this.height / 2)
    x.textAlign = 'center'
    x.textBaseline = 'middle'
    const share = (v: number) => Math.min(1, Math.max(0, (v - this.from) / (this.to - this.from)))
    const ring = (slices: Slice[], level: number) => {
      if (level >= edges.length) return
      for (const s of slices) {
        const from = share(s.start)
        const to = share(s.end)
        if (to - from < 1e-5) continue
        this.drawSlice(x, s, from * TURN - TURN / 4, to * TURN - TURN / 4, edges[level - 1], edges[level], level === 1, c)
        ring(s.kids, level + 1)
      }
    }
    // While it turns, the neighbours of the open slice are still in sight.
    const depth = rings(this.at)
    const peers = this.at.up ? [...slicesOf(this.at.up)].filter((s) => rings(s) === depth && s.up === this.at.up) : [this.at]
    ring(peers.flatMap((p) => p.kids), 1)
    this.drawMiddle(x, edges[0], c.ink, c.soft, c.serif || SERIF, c.sans || SANS)
  }

  private drawSlice(
    x: CanvasRenderingContext2D, s: Slice, a: number, z: number, inner: number, outer: number, first: boolean,
    c: ReturnType<typeof mapColours>,
  ) {
    const middle = (inner + outer) / 2
    const arc = (z - a) * middle
    const deep = outer - inner
    const book = s.placed?.book
    const dim = this.selected !== null && s !== this.selected && book !== undefined
    x.beginPath()
    x.arc(0, 0, Math.max(0, outer - 1), a, z)
    x.arc(0, 0, inner + 1, z, a, true)
    x.closePath()
    x.globalAlpha = dim ? 0.35 : 1
    x.fillStyle = book ? (c.edge ? c.ink : coverColorCss(book.title)) : first ? c.first : c.ring
    x.fill()
    x.strokeStyle = s === this.selected ? c.ink : (!book && c.edge) || c.paper
    x.lineWidth = arc > 8 ? 2 : 0.6
    x.stroke()
    if (arc <= 10) {
      x.globalAlpha = 1
      return
    }
    x.fillStyle = book ? CREAM : first ? c.onFirst : c.ink
    x.font = `${book ? '' : '600 '}${arc > 16 ? '13' : arc > 12 ? '11' : '10'}px ${c.sans || SANS}`
    const width = (t: string) => x.measureText(t).width
    const turn = (a + z) / 2
    x.save()
    x.rotate(turn)
    x.translate(middle, 0)
    if (!book && arc > width(s.name) + 10 && deep > 18) {
      // Along the ring, never upside down.
      x.rotate(Math.sin(turn) > 0.02 ? -Math.PI / 2 : Math.PI / 2)
      x.fillText(s.name, 0, 0)
    } else {
      if (Math.cos(turn) < 0) x.rotate(Math.PI)
      const lines = labelLines(s.name, deep - 8, !book && arc > 28, width)
      lines.forEach((line, i) => x.fillText(line, 0, (i - (lines.length - 1) / 2) * 13))
    }
    x.restore()
    x.globalAlpha = 1
  }

  private drawMiddle(x: CanvasRenderingContext2D, inner: number, ink: string, soft: string, serif: string, sans: string) {
    let size = 16
    const font = () => {
      x.font = `600 ${String(size)}px ${serif}`
    }
    font()
    const lines: string[] = []
    for (const word of this.at.say.split(' ')) {
      const joined = lines.length > 0 ? `${lines[lines.length - 1]} ${word}` : word
      if (lines.length > 0 && x.measureText(joined).width < inner * 1.6) lines[lines.length - 1] = joined
      else lines.push(word)
    }
    while (size > 9 && (lines.some((l) => x.measureText(l).width > inner * 1.7) || lines.length * size > inner)) {
      size--
      font()
    }
    x.fillStyle = ink
    const step = size + 2
    lines.forEach((l, i) => x.fillText(l, 0, (i - lines.length / 2) * step))
    x.font = `12px ${sans}`
    x.fillStyle = soft
    x.fillText(countBooks(this.at.count), 0, (lines.length * step) / 2 + 5)
    if (this.at.up) x.fillText('‹ Back', 0, (lines.length * step) / 2 + 21)
  }
}
