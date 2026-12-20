/** Lower case, accents removed, runs of non-letters/digits become one space, trimmed. */
export function normalizeSearch(s: string): string {
  return s.toLowerCase().normalize("NFD").replace(/\p{M}+/gu, "")
    .replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}

/** 1813 -> "1810s". */
export function decadeLabel(year: number): string {
  return `${Math.floor(year / 10) * 10}s`;
}
