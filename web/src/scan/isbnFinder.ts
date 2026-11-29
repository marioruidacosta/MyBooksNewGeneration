/**
 * The scanner's ISBN rules, as the app's `IsbnFinder.kt` (the same cases test both): a barcode counts only as a book's
 * EAN-13 (978 or 979, right check digit); in read text, the first ISBN-13 (978/979) whose check digit is right, or an
 * ISBN-10 (last character may be X) printed after "ISBN" as a number of its own. Never an ISBN-10 cut out of longer
 * digits: the digits under a barcode read with one missed often make a "valid" ISBN-10 of another book. Returned as
 * printed, uppercase; lookups normalise it to 13 digits.
 */

function check13(d: string): boolean {
  let total = 0
  for (let i = 0; i < 12; i++) total += Number(d[i]) * (i % 2 === 0 ? 1 : 3)
  return (10 - (total % 10)) % 10 === Number(d[12])
}

function check10(d: string): boolean {
  let total = 0
  for (let i = 0; i < 10; i++) total += (d[i] === 'X' ? 10 : Number(d[i])) * (10 - i)
  return total % 11 === 0
}

/** Whether [digits] (13 digits, or 10 with a final X allowed) has a right check digit. */
export function isbnCheckOk(digits: string): boolean {
  if (/^\d{13}$/.test(digits)) return check13(digits)
  if (/^\d{9}[\dX]$/.test(digits)) return check10(digits)
  return false
}

/** Whether a barcode's text is a book's: EAN-13 starting 978 or 979 with a right check digit. */
export const isBookBarcode = (raw: string): boolean => /^97[89]\d{10}$/.test(raw) && check13(raw)

/** The first ISBN in [text] as printed (13 or 10 characters), or null. */
export function findIsbn(text: string): string | null {
  const read = text.toUpperCase().replace(/O/g, '0')
  for (const run of read.matchAll(/[0-9X][0-9X\- ]{8,20}[0-9X]/g)) {
    const d = run[0].replace(/[^0-9X]/g, '')
    for (let i = 0; i + 13 <= d.length; i++) {
      const c = d.slice(i, i + 13)
      if (/^97[89]\d{10}$/.test(c) && check13(c)) return c
    }
    const labelled = /[I1L][S5]BN[\s:.-]*$/.test(read.slice(0, run.index))
    if (labelled && /^\d{9}[\dX]$/.test(d) && check10(d)) return d
  }
  return null
}
