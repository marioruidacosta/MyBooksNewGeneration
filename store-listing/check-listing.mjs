// Checks the store texts in README.md against Google Play's limits, counted as Play counts them (characters, so an
// accent or "…" is one). Run: node store-listing/check-listing.mjs
import { readFileSync } from 'node:fs'

const LIMITS = {
  'App name': 30, 'Short description': 80, 'Full description': 4000, "What's new": 500,
  'Nome da app': 30, 'Descrição breve': 80, 'Descrição completa': 4000, Novidades: 500,
}

const lines = readFileSync(new URL('./README.md', import.meta.url), 'utf8').split(/\r?\n/)

/** The quoted block ("> …") under a bold label, as the text to paste: one line per quoted line. */
function field(label) {
  const start = lines.findIndex((l) => l.startsWith(`**${label}**`))
  if (start < 0) return null
  const out = []
  for (const line of lines.slice(start + 1)) {
    if (line.startsWith('**') || line.startsWith('#')) break
    if (line.startsWith('>')) out.push(line.replace(/^> ?/, ''))
  }
  return out.length > 0 ? out.join('\n').trim() : null
}

let failed = false
for (const [label, limit] of Object.entries(LIMITS)) {
  const text = field(label)
  const size = text === null ? null : [...text].length
  const ok = size !== null && size <= limit
  if (!ok) failed = true
  console.log(`${ok ? 'ok  ' : 'FAIL'} ${label}: ${size === null ? 'missing' : `${size}/${limit}`}`)
}
process.exit(failed ? 1 : 0)
