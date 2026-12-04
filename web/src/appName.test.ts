import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { APP_FILE_PREFIX, APP_NAME } from './appName'

const WEB = join(__dirname, '..')

/** Every source file of the site (not tests, not the git-excluded local harnesses). */
function sources(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name)
    if (statSync(path).isDirectory()) return sources(path)
    return /\.(ts|tsx)$/.test(name) && !/\.test\.|scanPreview|preview\.tsx/.test(name) ? [path] : []
  })
}

/**
 * Lines that keep the old name on purpose. None is read by a person:
 * - addresses that must not change;
 * - storage, database and cache names, and an event name (changing them would lose what devices kept);
 * - messages for the developer in the console.
 */
const KEPT = [
  /MyBooksNewGeneration/,
  /github\.io\/MyBooks/,
  /['"`]mybooks[.:]/,
  /openDB\(`mybooks-/,
  /`mybooks-library-/,
  /cacheName: 'mybooks-/,
  /console\.(warn|error|info)\(/,
  /`MyBooks: \$\{missing/,
]

describe('the app name', () => {
  it('isLibravio', () => {
    expect(APP_NAME).toBe('Libravio')
    expect(APP_FILE_PREFIX).toBe('libravio')
  })

  it('noVisibleMyBooksLeftOnTheWeb', () => {
    const left = sources(join(WEB, 'src')).flatMap((file) =>
      readFileSync(file, 'utf8')
        .split('\n')
        .map((line, i) => ({ file, line, i }))
        .filter(({ line }) => !/^\s*(\/\/|\*|\/\*)/.test(line))
        .filter(({ line }) => /MyBooks|mybooks-/.test(line) && !KEPT.some((k) => k.test(line)))
        .map(({ file, line, i }) => `${file.slice(WEB.length + 1)}:${String(i + 1)}: ${line.trim()}`),
    )
    expect(left).toEqual([])
  })

  it('manifestAndPageTitleSayLibravio', () => {
    const manifest = JSON.parse(readFileSync(join(WEB, 'public', 'manifest.webmanifest'), 'utf8')) as { name: string; short_name: string }
    expect(manifest.name).toBe('Libravio')
    expect(manifest.short_name).toBe('Libravio')
    const page = readFileSync(join(WEB, 'index.html'), 'utf8')
    expect(page).toContain('<title>Libravio</title>')
    expect(page).toContain('<meta name="apple-mobile-web-app-title" content="Libravio" />')
    // A root path, as the other icons: Vite adds the base, so a deep link such as /app/book/1 still finds it.
    expect(page).toContain('<link rel="icon" href="/favicon.svg"')
  })
})
