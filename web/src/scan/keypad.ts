import { isbnCheckOk } from './isbnFinder'

/** What has been typed on the ISBN keypad (as the app's `IsbnKeypadState`): digits, and an X only as the 10th. */
export type Keypad = { digits: string }

export type KeypadKey = '0' | '1' | '2' | '3' | '4' | '5' | '6' | '7' | '8' | '9' | 'X' | 'back' | { prefix: '978' | '979' }

const PREFIX = /^97[89]/

export function press(k: Keypad, key: KeypadKey): Keypad {
  const d = k.digits
  if (typeof key === 'object') return { digits: (key.prefix + (PREFIX.test(d) ? d.slice(3) : d)).slice(0, 13) }
  if (key === 'back') return { digits: d.slice(0, -1) }
  if (key === 'X') return d.length === 9 && !PREFIX.test(d) ? { digits: d + 'X' } : k
  if (d.length >= 13 || d.endsWith('X')) return k
  return { digits: d + key }
}

/**
 * Text typed or pasted into the number box, as if its characters were pressed: a leading "ISBN", "ISBN-10:" or
 * "ISBN-13:" and anything not a digit or X are dropped, and the keys' rules hold (13 at most, X only as the 10th).
 */
export function fromText(text: string): Keypad {
  let k: Keypad = { digits: '' }
  for (const c of text.toUpperCase().replace(/^\s*ISBN(?:-1[03])?\s*:?/, '')) {
    if (/[0-9]/.test(c)) k = press(k, c as KeypadKey)
    else if (c === 'X') k = press(k, 'X')
  }
  return k
}

/** "978 972 004714 4" for an ISBN-13 (and anything starting 978/979), "9 720 04714 3" for an ISBN-10. */
export function grouped(k: Keypad): string {
  const sizes = PREFIX.test(k.digits) ? [3, 3, 6, 1] : [1, 3, 5, 1]
  const parts: string[] = []
  let at = 0
  for (const n of sizes) {
    if (at >= k.digits.length) break
    parts.push(k.digits.slice(at, at + n))
    at += n
  }
  return parts.join(' ')
}

/** Right or wrong once the number is complete (13 starting 978/979, or 10 not starting so); typing until then. */
export function verdict(k: Keypad): 'typing' | 'right' | 'wrong' {
  const d = k.digits
  const complete = d.length === 13 || (d.length === 10 && !PREFIX.test(d))
  if (!complete) return 'typing'
  return (d.length === 10 || PREFIX.test(d)) && isbnCheckOk(d) ? 'right' : 'wrong'
}
