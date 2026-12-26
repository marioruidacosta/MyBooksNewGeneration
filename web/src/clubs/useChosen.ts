import { useCallback, useState } from 'react'

/** Ticked ids, never more than [max]. */
export function useChosen(max: number) {
  const [chosen, setChosen] = useState<ReadonlySet<string>>(new Set())
  const toggle = useCallback((id: string) => {
    setChosen((old) => {
      const next = new Set(old)
      if (!next.delete(id) && next.size < max) next.add(id)
      return next
    })
  }, [max])
  return { chosen, toggle }
}
