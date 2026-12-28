import { hitDot, isSettled, settle, tick, type Dot, type Network } from './libraryMap'
import { clearCanvas, countBooks, mapColours, SANS, SERIF, showTip, watchStage } from './mapCanvas'

/** Where the drawing is looked at from: a point of it is shown at x × k + its own x. */
export type Camera = { k: number; x: number; y: number }

const MOST = 8
/** A press that moves less than this is a tap. */
const TAP = 5
const FRAME_MS = 10

export type StageParts = {
  box: HTMLElement
  /** Lines and circles, under the covers. */
  under: HTMLCanvasElement
  labels: HTMLCanvasElement
  tip: HTMLElement
  /** The covers' layer: moved and scaled as one, each cover at its own spot in it. */
  layer: HTMLElement
  covers: Map<string, HTMLElement>
}

const cut = (t: string, n: number) => (t.length > n ? `${t.slice(0, n - 1).trimEnd()}…` : t)

/** Draws the network and moves it with a finger, a mouse or the zoom buttons. React only gives it its elements. */
export class NetworkStage {
  /** Null while the whole drawing is kept in view by itself. */
  camera: Camera | null
  private at: Camera = { k: 1, x: 0, y: 0 }
  private width = 0
  private height = 0
  private frame = 0
  private selected: Dot | null = null
  private readonly downs = new Map<number, [number, number]>()
  private moved = 0
  private dragged: Dot | null = null
  private readonly stops: (() => void)[] = []

  constructor(
    private readonly net: Network,
    private readonly parts: StageParts,
    camera: Camera | null,
    calm: boolean,
    private readonly onTap: (dot: Dot | null) => void,
  ) {
    this.camera = camera
    const { box } = parts
    this.measure()
    // The first steps are a tangle: they are not shown. A big library may need longer than that to calm down.
    settle(net, this.narrow, calm ? 400 : 120)
    this.stops.push(watchStage(box, () => {
      this.measure()
      this.draw()
    }))
    const on = <K extends keyof HTMLElementEventMap>(name: K, run: (e: HTMLElementEventMap[K]) => void, options?: AddEventListenerOptions) => {
      box.addEventListener(name, run, options)
      this.stops.push(() => box.removeEventListener(name, run, options))
    }
    on('pointerdown', (e) => this.down(e))
    on('pointermove', (e) => this.move(e))
    on('pointerup', (e) => this.up(e, true))
    on('pointercancel', (e) => this.up(e, false))
    on('pointerleave', () => showTip(parts.tip, box, null, 0, 0))
    on('wheel', (e) => {
      // Rolling out of a drawing that is already whole scrolls the page.
      if (e.deltaY > 0 && this.at.k <= this.whole().k * 1.001) return
      e.preventDefault()
      const [x, y] = this.point(e)
      this.zoom(Math.exp(-e.deltaY * 0.0015), x, y)
    }, { passive: false })
    this.draw()
    this.run(calm)
  }

  stop() {
    cancelAnimationFrame(this.frame)
    for (const s of this.stops) s()
    for (const n of this.net.nodes) n.held = null
  }

  select(dot: Dot | null) {
    this.selected = dot
    this.draw()
  }

  zoom(by: number, x = this.width / 2, y = this.height / 2) {
    const whole = this.whole()
    const k = Math.min(MOST, Math.max(whole.k, this.at.k * by))
    this.camera = k === whole.k ? null : { k, x: x - ((x - this.at.x) * k) / this.at.k, y: y - ((y - this.at.y) * k) / this.at.k }
    this.draw()
  }

  /** The zoom buttons: around what is selected, when it is in sight, or else around the middle. */
  zoomIn(by: number) {
    const s = this.selected
    const x = s ? s.x * this.at.k + this.at.x : -1
    const y = s ? s.y * this.at.k + this.at.y : -1
    if (x < 0 || y < 0 || x > this.width || y > this.height) return this.zoom(by)
    this.zoom(by, x, y)
    if (by <= 1 || !this.camera) return
    // A step towards the middle each time, so its books come into sight around it.
    this.camera = { ...this.camera, x: this.camera.x + (this.width / 2 - x) / 2, y: this.camera.y + (this.height / 2 - y) / 2 }
    this.draw()
  }

  showAll() {
    this.camera = null
    this.draw()
  }

  private get narrow() {
    return this.width < 600
  }

  private measure() {
    this.width = this.parts.box.clientWidth
    this.height = this.parts.box.clientHeight
  }

  private run(calm: boolean) {
    cancelAnimationFrame(this.frame)
    const step = () => {
      if (isSettled(this.net)) return
      if (calm) settle(this.net, this.narrow, FRAME_MS)
      else tick(this.net, this.narrow)
      // With less motion only the settled drawing shows.
      if (!calm || isSettled(this.net)) this.draw()
      this.frame = requestAnimationFrame(step)
    }
    this.frame = requestAnimationFrame(step)
  }

  /** The camera that shows everything. */
  private whole(): Camera {
    let left = -1
    let top = -1
    let right = 1
    let bottom = 1
    for (const n of this.net.nodes) {
      left = Math.min(left, n.x)
      right = Math.max(right, n.x)
      top = Math.min(top, n.y)
      bottom = Math.max(bottom, n.y)
    }
    const pad = 24
    const k = Math.max(0.02, Math.min((this.width - pad * 2) / (right - left), (this.height - pad * 2) / (bottom - top), 2))
    return { k, x: this.width / 2 - (k * (left + right)) / 2, y: this.height / 2 - (k * (top + bottom)) / 2 }
  }

  private point(e: MouseEvent): [number, number] {
    const r = this.parts.box.getBoundingClientRect()
    return [e.clientX - r.left, e.clientY - r.top]
  }

  private world(x: number, y: number): [number, number] {
    return [(x - this.at.x) / this.at.k, (y - this.at.y) / this.at.k]
  }

  private hit(x: number, y: number): Dot | null {
    return hitDot(this.net, ...this.world(x, y), 8 / this.at.k)
  }

  private down(e: PointerEvent) {
    this.parts.box.setPointerCapture?.(e.pointerId)
    const p = this.point(e)
    this.downs.set(e.pointerId, p)
    if (this.downs.size === 1) {
      this.moved = 0
      this.dragged = this.hit(...p)
    } else {
      this.letGo()
      this.moved = TAP + 1
    }
  }

  private move(e: PointerEvent) {
    const p = this.point(e)
    const was = this.downs.get(e.pointerId)
    if (!was) {
      const over = e.pointerType === 'mouse' ? this.hit(...p) : null
      showTip(this.parts.tip, this.parts.box, over && tipOf(over), ...p)
      return
    }
    this.moved += Math.hypot(p[0] - was[0], p[1] - was[1])
    this.downs.set(e.pointerId, p)
    if (this.moved <= TAP) return
    showTip(this.parts.tip, this.parts.box, null, 0, 0)
    if (this.downs.size === 2) {
      const [other] = [...this.downs].filter(([id]) => id !== e.pointerId).map(([, q]) => q)
      this.camera = { ...this.at, x: this.at.x + (p[0] - was[0]) / 2, y: this.at.y + (p[1] - was[1]) / 2 }
      this.at = this.camera
      const by = Math.hypot(p[0] - other[0], p[1] - other[1]) / Math.max(1, Math.hypot(was[0] - other[0], was[1] - other[1]))
      this.zoom(by, (p[0] + other[0]) / 2, (p[1] + other[1]) / 2)
    } else if (this.dragged) {
      this.camera ??= this.at
      this.dragged.held = this.world(...p)
      if (this.net.heat < 0.15) {
        this.net.heat = 0.3
        this.run(false)
      }
    } else if (this.downs.size === 1) {
      this.camera = { ...this.at, x: this.at.x + p[0] - was[0], y: this.at.y + p[1] - was[1] }
      this.draw()
    }
  }

  private up(e: PointerEvent, done: boolean) {
    if (!this.downs.delete(e.pointerId)) return
    this.letGo()
    if (done && this.moved <= TAP) this.onTap(this.hit(...this.point(e)))
  }

  private letGo() {
    if (this.dragged) this.dragged.held = null
    this.dragged = null
  }

  private draw() {
    const { under, labels, layer, covers, box } = this.parts
    this.at = this.camera ?? this.whole()
    const { k, x: left, y: top } = this.at
    const lit = this.selected && new Set([this.selected, ...this.selected.near])
    layer.style.transform = `translate(${String(left)}px, ${String(top)}px) scale(${String(k)})`
    for (const n of this.net.nodes) {
      const cover = n.kind === 'book' ? covers.get(n.key) : undefined
      if (!cover) continue
      cover.style.transform = `translate(${n.x.toFixed(2)}px, ${n.y.toFixed(2)}px)`
      cover.style.opacity = lit && !lit.has(n) ? '0.14' : '1'
    }
    const x = clearCanvas(under, this.width, this.height)
    const text = clearCanvas(labels, this.width, this.height)
    if (!x || !text) return
    const c = mapColours(box)
    for (const { book, hub } of this.net.links) {
      const on = !lit || book === this.selected || hub === this.selected
      x.globalAlpha = on ? (lit ? 0.9 : 0.5) : 0.08
      x.strokeStyle = c.edge || c[hub.kind as 'tag' | 'author']
      x.lineWidth = Math.sqrt(k)
      x.beginPath()
      x.moveTo(book.x * k + left, book.y * k + top)
      x.lineTo(hub.x * k + left, hub.y * k + top)
      x.stroke()
    }
    for (const n of this.net.nodes) {
      if (n.kind === 'book') continue
      x.globalAlpha = lit && !lit.has(n) ? 0.14 : 1
      x.beginPath()
      x.arc(n.x * k + left, n.y * k + top, n.r * k, 0, 7)
      x.fillStyle = c[n.kind]
      x.fill()
      x.lineWidth = 2 * k
      x.strokeStyle = c.edge || c.paper
      x.stroke()
    }
    const s = this.selected
    if (s) {
      text.strokeStyle = c.ink
      text.lineWidth = 2
      if (s.kind === 'book') text.strokeRect((s.x - 8) * k + left, (s.y - 11) * k + top, 16 * k, 22 * k)
      else {
        text.beginPath()
        text.arc(s.x * k + left, s.y * k + top, (s.r + 3) * k, 0, 7)
        text.stroke()
      }
    }
    this.drawNames(text, lit, c.ink, c.paper, c.serif || SERIF, c.sans || SANS)
  }

  /** The names that fit, the most important first; the closer the look, the more of them. */
  private drawNames(x: CanvasRenderingContext2D, lit: Set<Dot> | null, ink: string, paper: string, serif: string, sans: string) {
    const { k, x: left, y: top } = this.at
    const rank = (n: Dot) => (n === this.selected ? 1e6 : n.kind === 'tag' ? 1e5 : 0) + (n.kind === 'book' ? 0 : n.near.length)
    const named = this.net.nodes
      .filter((n) => (lit ? lit.has(n) : n.kind === 'tag' || (n.kind === 'author' && (n.near.length >= 5 || k > 0.9)) || k > 2.4))
      .sort((a, b) => rank(b) - rank(a))
    const used: [number, number, number, number][] = []
    x.textAlign = 'center'
    x.textBaseline = 'middle'
    x.lineJoin = 'round'
    x.lineWidth = 4
    for (const n of named) {
      const name = n.kind === 'book' ? cut(n.name, 24) : n.name
      x.font = n.kind === 'tag' ? `600 14px ${serif}` : `${n.kind === 'author' ? '600 ' : ''}12px ${sans}`
      const half = x.measureText(name).width / 2 + 3
      // Under its dot, never on it.
      const py = n.y * k + top + n.r * k + (n.kind === 'tag' ? 11 : 9)
      // Whole names: moved in from the edges, and from under the zoom buttons.
      const right = this.width - (py > this.height - 168 ? 60 : 4)
      const px = Math.max(half + 4, Math.min(right - half, n.x * k + left))
      if (py < 0 || py > this.height || n.x * k + left < 0 || n.x * k + left > this.width) continue
      if (used.some((u) => px - half < u[2] && px + half > u[0] && py - 8 < u[3] && py + 8 > u[1])) continue
      used.push([px - half, py - 8, px + half, py + 8])
      x.strokeStyle = paper
      x.strokeText(name, px, py)
      x.fillStyle = ink
      x.fillText(name, px, py)
    }
  }
}

const tipOf = (n: Dot) => (n.placed ? [n.name, n.placed.book.authors].filter((t) => t !== '').join(' · ') : `${n.name} · ${countBooks(n.near.length)}`)
