import { useEffect, useRef, useState } from 'react'
import type { Occasion } from './occasion'
import { type OwlKind, owlSrc } from './owl'

/** How long an outfit may keep its place empty before the plain owl stands in for it. */
const SLOW_MS = 1000

/**
 * The owl, dressed for [occasion] or plain. An outfit that can't be fetched (offline, say) gives way to the plain owl,
 * which the app keeps; so does a slow one, until it arrives. Decoration only: screen readers skip it.
 */
export function OwlPicture({ kind, occasion, size, className }: {
  kind: OwlKind
  occasion?: Occasion
  size?: number
  className?: string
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

  return <img ref={img} className={className} src={src} alt="" width={size} height={size} onError={() => setMissing(dressed)} />
}
