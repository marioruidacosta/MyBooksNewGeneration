import { QUOTES, type BookQuote } from './quotes'

/** The index of the quote shown at the last start, on this device. */
const LAST_KEY = 'libravio.startQuote.last'

function lastShown(): number | null {
  try {
    const stored = window.localStorage.getItem(LAST_KEY)
    const n = stored === null ? NaN : Number(stored)
    return Number.isInteger(n) && n >= 0 && n < QUOTES.length ? n : null
  } catch {
    return null
  }
}

/** A quote for this start, at random, but never the one shown at the last start (when there is more than one). */
export function pickStartQuote(random: () => number = Math.random): BookQuote {
  const last = QUOTES.length > 1 ? lastShown() : null
  // Draw among the others, each as likely, then step over the last one.
  const choices = QUOTES.length - (last === null ? 0 : 1)
  let i = Math.min(choices - 1, Math.floor(random() * choices))
  if (last !== null && i >= last) i += 1
  try {
    window.localStorage.setItem(LAST_KEY, String(i))
  } catch {
    // Not kept this time: the next start may repeat it.
  }
  return QUOTES[i]
}
