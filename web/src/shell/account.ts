import { createContext } from 'react'

/** The signed-in account's email; null before sign-in. */
export const AccountEmailContext = createContext<string | null>(null)

/** Up to two initials of a name ("Mario Costa" → "MC"); else the first letter of [fallback]. */
export function initials(name: string | undefined, fallback: string): string {
  const words = (name ?? '').trim().split(/\s+/).filter(Boolean)
  const letters = words.length > 1 ? words[0][0] + words[words.length - 1][0] : (words[0]?.[0] ?? fallback.trim()[0] ?? '?')
  return letters.toUpperCase()
}
