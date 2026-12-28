/** What the two drawings of the library share: sharp canvases, the look's colours, and the label that follows a mouse. */

export const SANS = 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif'
export const SERIF = '"Literata Variable", Literata, Georgia, serif'

const NAMES = {
  paper: '--paper', ring: '--paper-deeper', ink: '--ink', soft: '--ink-soft',
  first: '--teal-soft', onFirst: '--on-teal-soft', author: '--map-author', tag: '--map-tag',
  /** Set only by a look without colours: lines and rings are drawn in it, and books' slices in the text's colour. */
  edge: '--map-edge', serif: '--serif', sans: '--sans',
} as const
export type MapColours = Record<keyof typeof NAMES, string>

export function mapColours(el: Element): MapColours {
  const style = getComputedStyle(el)
  return Object.fromEntries(Object.entries(NAMES).map(([k, v]) => [k, style.getPropertyValue(v).trim()])) as MapColours
}

/** [canvas] cleared, at the screen's own sharpness, drawing in CSS pixels; null where there is no canvas. */
export function clearCanvas(canvas: HTMLCanvasElement, width: number, height: number): CanvasRenderingContext2D | null {
  const x = canvas.getContext('2d')
  if (!x) return null
  const sharp = window.devicePixelRatio || 1
  const w = Math.round(width * sharp)
  const h = Math.round(height * sharp)
  if (canvas.width !== w || canvas.height !== h) {
    canvas.width = w
    canvas.height = h
  }
  x.setTransform(sharp, 0, 0, sharp, 0, 0)
  x.clearRect(0, 0, width, height)
  return x
}

/** Runs [again] whenever [box] changes size or the look changes, until the returned function is called. */
export function watchStage(box: Element, again: () => void): () => void {
  const size = typeof ResizeObserver === 'function' ? new ResizeObserver(again) : null
  size?.observe(box)
  const look = new MutationObserver(again)
  look.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] })
  const dark = typeof window.matchMedia === 'function' ? window.matchMedia('(prefers-color-scheme: dark)') : null
  dark?.addEventListener?.('change', again)
  return () => {
    size?.disconnect()
    look.disconnect()
    dark?.removeEventListener?.('change', again)
  }
}

/** Shows [text] beside the mouse at ([x], [y]) of [box], or hides the label when there is none. */
export function showTip(tip: HTMLElement, box: HTMLElement, text: string | null, x: number, y: number) {
  tip.hidden = text === null
  box.toggleAttribute('data-over', text !== null)
  if (text === null) return
  tip.textContent = text
  const left = Math.max(4, Math.min(x + 12, box.clientWidth - tip.offsetWidth - 6))
  tip.style.transform = `translate(${String(left)}px, ${String(Math.max(4, y - 36))}px)`
}

export const countBooks = (n: number) => (n === 1 ? '1 book' : `${String(n)} books`)
