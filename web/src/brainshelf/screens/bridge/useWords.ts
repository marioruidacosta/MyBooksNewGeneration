import { useEffect, useState } from 'react'
import { WordIndex } from '../../core/wordIndex'

let loading: Promise<WordIndex> | null = null

async function lines(name: string): Promise<string[]> {
  const response = await fetch(`${import.meta.env.BASE_URL}words/${name}`)
  if (!response.ok) throw new Error(`${name}: ${response.status}`)
  return (await response.text()).split('\n').map((l) => l.trim()).filter((l) => l.length > 0)
}

/** Fetches both lists once per page; a failure is forgotten so the next visit tries again. */
function loadWords(): Promise<WordIndex> {
  loading ??= Promise.all([lines('words.txt'), lines('common-words.txt')])
    .then(([all, common]) => new WordIndex(all, new Set(common)))
    .catch((e: unknown) => {
      loading = null
      throw e
    })
  return loading
}

/**
 * The autocomplete index, or null while loading or when the lists cannot be fetched (links still work, without
 * suggestions). Nothing is fetched while not [enabled] (a finished Bridge needs no suggestions).
 */
export function useWords(enabled = true): WordIndex | null {
  const [index, setIndex] = useState<WordIndex | null>(null)
  useEffect(() => {
    if (!enabled) return
    let live = true
    loadWords().then(
      (loaded) => {
        if (live) setIndex(loaded)
      },
      () => undefined,
    )
    return () => {
      live = false
    }
  }, [enabled])
  return index
}
