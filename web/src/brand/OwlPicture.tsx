import { type RefObject, useContext, useEffect, useRef, useState } from 'react'
import type { Occasion } from './occasion'
import { type OwlKind, owlSrc } from './owl'
import { clipSrc, frameAt, frameStyle, MOVES, type OwlMove, restAt } from './owlClips'
import { OwlsHidden } from './owlsHidden'
import { prefersReducedMotion } from '../ui/motion'

/** How long an outfit may keep its place empty before the plain owl stands in for it. */
const SLOW_MS = 1000

/** The still picture, moved out of its own box: the clip's frame, its background, shows instead. */
const AWAY = '-9999px 0px'

/**
 * Plays [move], and gives the frame to show now: 0 for the still owl, null when it isn't moving at all. The clip is
 * asked for once the page and the still owl ([img]) have loaded; if it can't be fetched, the owl stays still. Behind the
 * opening it waits.
 */
function useMove(img: RefObject<HTMLImageElement | null>, move: OwlMove | undefined, occasion: Occasion | undefined, reducedMotion: boolean): number | null {
  const [frame, setFrame] = useState<number | null>(null)
  const hidden = useContext(OwlsHidden)
  useEffect(() => {
    if (!move || reducedMotion || hidden) return
    const { startMs, latestMs = Infinity } = MOVES[move]
    const appeared = performance.now()
    let gone = false
    let timer: ReturnType<typeof setTimeout> | undefined
    const play = () => {
      const arrived = performance.now()
      if (gone || arrived - appeared > latestMs) return
      const start = Math.max(appeared + startMs, arrived)
      const step = () => {
        const ms = Math.max(0, performance.now() - start)
        const next = frameAt(move, ms)
        setFrame(next)
        if (next !== null) timer = setTimeout(step, restAt(move, ms))
      }
      timer = setTimeout(step, start - arrived)
    }
    const still = img.current
    const ask = () => {
      if (still && !still.complete) return still.addEventListener('load', ask, { once: true })
      const clip = new Image()
      clip.src = clipSrc(move, occasion)
      // Decoded first where the browser can: the first frame then shows without a gap.
      if (clip.decode) clip.decode().then(play, () => {})
      else clip.onload = play
    }
    if (document.readyState === 'complete') ask()
    else window.addEventListener('load', ask, { once: true })
    return () => {
      gone = true
      clearTimeout(timer)
      window.removeEventListener('load', ask)
      still?.removeEventListener('load', ask)
      setFrame(null)
    }
  }, [img, move, occasion, reducedMotion, hidden])
  return frame
}

/**
 * The owl, dressed for [occasion] or plain. An outfit that can't be fetched (offline, say) gives way to the plain owl,
 * which the app keeps; so does a slow one, until it arrives. With a [move] it also moves, unless the person asked for
 * less motion. Decoration only: screen readers skip it.
 */
export function OwlPicture({ kind, occasion, size, className, move, reducedMotion = prefersReducedMotion() }: {
  kind: OwlKind
  occasion?: Occasion
  size?: number
  className?: string
  move?: OwlMove
  reducedMotion?: boolean
}) {
  const img = useRef<HTMLImageElement>(null)
  /** The outfit the plain owl stands in for. */
  const [missing, setMissing] = useState<string>()
  const dressed = owlSrc(kind, occasion)
  const src = missing === dressed ? owlSrc(kind) : dressed

  useEffect(() => {
    if (!occasion) return
    let late: HTMLImageElement | undefined
    const timer = setTimeout(() => {
      if (img.current?.complete) return
      late = new Image()
      late.onload = () => setMissing(undefined)
      late.src = dressed
      setMissing(dressed)
    }, SLOW_MS)
    return () => {
      clearTimeout(timer)
      if (late) late.onload = null
    }
  }, [occasion, dressed])

  const frame = useMove(img, move, occasion, reducedMotion)
  // While the plain owl stands in for its outfit, a dressed clip would not fit it. The still picture leaves after the
  // first frame, which looks almost the same: behind it, the browser has time to put the clip on the screen.
  const style = move && frame !== null && src === dressed
    ? { ...frameStyle(move, Math.max(1, frame), occasion), ...(frame === 0 ? { backgroundPosition: AWAY } : {}), ...(frame > 1 ? { objectPosition: AWAY } : {}) }
    : undefined

  return <img ref={img} className={className} src={src} alt="" width={size} height={size} style={style} onError={() => setMissing(dressed)} />
}
