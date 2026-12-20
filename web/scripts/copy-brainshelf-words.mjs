// Copies the Bridge word lists Brainshelf fetches at run time (app/words/) into web/public/words before `dev` and
// `build`. The copies are git-ignored; the lists live once, in tools/brainshelf/data.
import { copyFileSync, existsSync, mkdirSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const FILES = [
  ['tools/brainshelf/data/bridge/words.txt', 'words.txt'],
  ['tools/brainshelf/data/common-words.txt', 'common-words.txt'],
]

export function copyWords(repoRoot, outDir) {
  mkdirSync(outDir, { recursive: true })
  for (const [from, name] of FILES) {
    const source = join(repoRoot, from)
    if (!existsSync(source)) throw new Error(`copy-brainshelf-words: missing ${source}`)
    copyFileSync(source, join(outDir, name))
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const here = dirname(fileURLToPath(import.meta.url))
  copyWords(resolve(here, '..', '..'), resolve(here, '..', 'public', 'words'))
}
