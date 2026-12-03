// Checks the store texts in README.md against Google Play's limits, counted as Play counts them (characters, so an
// accent or "…" is one), and writes each as paste-ready text in paste/ (the README wraps lines; Play keeps every line
// break it is given). Run: node store-listing/check-listing.mjs
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'

const FIELDS = [
  ['en', 'App name', 'name', 30], ['en', 'Short description', 'short', 80], ['en', 'Full description', 'full', 4000],
  ['en', "What's new", 'whats-new', 500],
  ['pt', 'Nome da app', 'name', 30], ['pt', 'Descrição breve', 'short', 80], ['pt', 'Descrição completa', 'full', 4000],
  ['pt', 'Novidades', 'whats-new', 500],
]

const lines = readFileSync(new URL('./README.md', import.meta.url), 'utf8').split(/\r?\n/)

const isHeading = (l) => /\p{Lu}/u.test(l) && l === l.toUpperCase()

/**
 * The quoted block ("> …") under a bold label, as it is to be pasted: a wrapped line joins the one before it; a
 * bullet, a heading in capitals, and the line after a blank or a heading start a line of their own.
 */
function field(label) {
  const start = lines.findIndex((l) => l.startsWith(`**${label}**`))
  if (start < 0) return null
  const out = []
  for (const raw of lines.slice(start + 1)) {
    if (raw.startsWith('**') || raw.startsWith('#')) break
    if (!raw.startsWith('>')) continue
    const line = raw.replace(/^> ?/, '')
    const prev = out.length > 0 ? out[out.length - 1] : null
    const own = prev === null || prev === '' || line === '' || line.startsWith('•') || isHeading(line) || isHeading(prev)
    if (own) out.push(line.trim())
    else out[out.length - 1] = `${prev} ${line.trim()}`
  }
  return out.length > 0 ? out.join('\n').trim() : null
}

const pasteDir = new URL('./paste/', import.meta.url)
mkdirSync(pasteDir, { recursive: true })
let failed = false
for (const [lang, label, file, limit] of FIELDS) {
  const text = field(label)
  const size = text === null ? null : [...text].length
  const ok = size !== null && size <= limit
  if (!ok) failed = true
  if (text !== null) writeFileSync(new URL(`${lang}-${file}.txt`, pasteDir), `${text}\n`)
  console.log(`${ok ? 'ok  ' : 'FAIL'} ${label}: ${size === null ? 'missing' : `${size}/${limit}`}`)
}
process.exit(failed ? 1 : 0)
