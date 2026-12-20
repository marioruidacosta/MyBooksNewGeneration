import type { Kind } from '../core/kinds'
import { KIND_STYLE } from './kindStyle'

export function KindIcon({ kind, size = 32 }: { kind: Kind; size?: number }) {
  return (
    <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" focusable="false" fill={KIND_STYLE[kind].accent}>
      <path d={KIND_STYLE[kind].icon} />
    </svg>
  )
}
