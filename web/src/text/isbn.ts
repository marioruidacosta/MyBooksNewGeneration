/** As the app's `Isbn.normalize`: ISBN-10 or ISBN-13 (hyphens and spaces allowed) as 13 digits, or null. */
export function normalizeIsbn(raw: string): string | null {
  const s = raw.replace(/[-\s]/g, '').toUpperCase()
  const ean = (first12: string) =>
    (10 - (first12.split('').reduce((sum, c, i) => sum + Number(c) * (i % 2 === 0 ? 1 : 3), 0) % 10)) % 10
  if (s.length === 10) {
    if (!/^\d{9}[\dX]$/.test(s)) return null
    const sum = s.split('').reduce((acc, c, i) => acc + (10 - i) * (c === 'X' ? 10 : Number(c)), 0)
    if (sum % 11 !== 0) return null
    const body = `978${s.slice(0, 9)}`
    return body + String(ean(body))
  }
  if (s.length === 13 && /^97[89]\d{10}$/.test(s) && ean(s.slice(0, 12)) === Number(s[12])) return s
  return null
}
