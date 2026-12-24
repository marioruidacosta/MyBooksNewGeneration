import { useState } from 'react'
import type { Occasion } from './occasion'
import { type OwlKind, owlSrc } from './owl'

/**
 * The owl, dressed for [occasion] or plain. An outfit that can't be fetched (offline, say) gives way to the plain owl,
 * which the app keeps. Decoration only: screen readers skip it.
 */
export function OwlPicture({ kind, occasion, size, className }: {
  kind: OwlKind
  occasion?: Occasion
  size?: number
  className?: string
}) {
  const [failed, setFailed] = useState<string>()
  const dressed = owlSrc(kind, occasion)
  const src = failed === dressed ? owlSrc(kind) : dressed
  return <img className={className} src={src} alt="" width={size} height={size} onError={() => setFailed(dressed)} />
}
