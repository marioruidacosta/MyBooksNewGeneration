import type { Found } from './lookup'

/** What to do about an ISBN that isn't one, in both forms. */
export const INVALID_ISBN = 'Invalid ISBN. Check the digits, or leave it empty.'

/** What a book's details form holds, each as typed. */
export type Form = {
  title: string
  authors: string
  isbn: string
  publisher: string
  edition: string
  translator: string
  series: string
  seriesNumber: string
  year: string
  pages: string
  coverUrl: string
  description: string
  notes: string
  rating: number | null
}

export const EMPTY: Form = {
  title: '', authors: '', isbn: '', publisher: '', edition: '', translator: '', series: '', seriesNumber: '', year: '',
  pages: '', coverUrl: '', description: '', notes: '', rating: null,
}

/** This form with its empty fields taken from [found]; what was typed stays (as the app's `fillBlanks`). */
export function fillBlanks<T extends Omit<Form, 'notes' | 'rating'>>(form: T, found: Found, authors: string): T {
  const or = (typed: string, from: string | number | null | undefined) => (typed.trim() !== '' || from == null ? typed : String(from))
  return {
    ...form,
    title: or(form.title, found.title),
    authors: or(form.authors, authors),
    publisher: or(form.publisher, found.publisher),
    edition: or(form.edition, found.edition),
    translator: or(form.translator, found.translator),
    year: or(form.year, found.year),
    pages: or(form.pages, found.pages),
    coverUrl: or(form.coverUrl, found.coverUrl),
    description: or(form.description, found.description),
  }
}

export const text = (s: string, limit?: number): string | null => {
  const t = s.trim()
  return t === '' ? null : limit === undefined ? t : t.slice(0, limit)
}
export const whole = (s: string): number | null => (/^\d+$/.test(s.trim()) ? Number.parseInt(s.trim(), 10) : null)
