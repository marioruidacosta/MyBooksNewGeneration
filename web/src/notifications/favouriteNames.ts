/** A favourites pref (one name per line, as the app writes it) as its names. */
export const parseNames = (value: string | null | undefined): string[] =>
  (value ?? '').split('\n').map((s) => s.trim()).filter((s) => s !== '')

/** [names] with [name] (trimmed) added, unless blank or already there: [sameName] says who a name is. */
export function withName(names: string[], name: string, sameName: (name: string) => string): string[] {
  const clean = name.trim()
  return clean === '' || names.some((n) => sameName(n) === sameName(clean)) ? names : [...names, clean]
}
