/** Autocomplete over a word list: prefix matches, common words first, then alphabetical. */
export class WordIndex {
  private readonly sorted: string[]

  constructor(
    all: string[],
    private readonly common: Set<string>,
  ) {
    // Default sort compares UTF-16 code units, like Kotlin's String ordering.
    this.sorted = [...new Set(all.map((w) => w.trim().toLowerCase()).filter((w) => w.length > 0))].sort()
  }

  suggest(prefix: string, limit = 8): string[] {
    const p = prefix.trim().toLowerCase()
    if (p.length === 0) return []
    const matches: string[] = []
    for (let i = this.lowerBound(p); i < this.sorted.length && this.sorted[i].startsWith(p); i++) {
      matches.push(this.sorted[i])
    }
    // Stable partition: each group stays alphabetical.
    return [...matches.filter((w) => this.common.has(w)), ...matches.filter((w) => !this.common.has(w))].slice(0, limit)
  }

  has(word: string): boolean {
    const w = word.trim().toLowerCase()
    const i = this.lowerBound(w)
    return i < this.sorted.length && this.sorted[i] === w
  }

  /** Index of the first word >= key. */
  private lowerBound(key: string): number {
    let lo = 0
    let hi = this.sorted.length
    while (lo < hi) {
      const mid = (lo + hi) >>> 1
      if (this.sorted[mid] < key) lo = mid + 1
      else hi = mid
    }
    return lo
  }
}
