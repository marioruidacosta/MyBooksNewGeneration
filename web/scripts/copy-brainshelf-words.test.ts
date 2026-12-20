import { mkdtempSync, readFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { copyWords } from './copy-brainshelf-words.mjs'

const repo = resolve(process.cwd(), '..')

describe('copy-brainshelf-words', () => {
  it('copiesBothWordLists', () => {
    const out = mkdtempSync(join(tmpdir(), 'words-'))
    copyWords(repo, out)
    expect(readFileSync(join(out, 'words.txt'))).toEqual(readFileSync(join(repo, 'tools/brainshelf/data/bridge/words.txt')))
    expect(readFileSync(join(out, 'common-words.txt'))).toEqual(readFileSync(join(repo, 'tools/brainshelf/data/common-words.txt')))
  })
})
