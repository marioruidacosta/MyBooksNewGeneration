import { useMemo } from 'react'
import { prefersReducedMotion } from '../../ui/motion'

/** Whether arcade motion classes (pulse, shine, pop, shake) may render: off under reduce motion. */
export function useMotion(): boolean {
  return useMemo(() => !prefersReducedMotion(), [])
}
