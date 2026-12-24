import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { OCCASIONS } from './occasion'

const DOCS = join(__dirname, '..', '..', '..', 'docs')

describe('the website', () => {
  it('showsTheOwlFaceLeftOfItsName', () => {
    const page = readFileSync(join(DOCS, 'index.html'), 'utf8')
    expect(page).toMatch(/<h1 class="brand"><img src="owl-face\.webp" alt="" width="\d+" height="\d+" data-seasonal>Libravio<\/h1>/)
    // occasion.js dresses it for the day; without scripts it stays the plain face.
    expect(page).toContain('<script src="occasion.js" defer></script>')
  })

  it('everyOwlOnThePublicPagesExists', () => {
    const shown = ['index', 'community-rules', 'delete-account', 'privacy', 'test'].map((name) => {
      const owl = /<img[^>]*src="(owl[^"]*)"/.exec(readFileSync(join(DOCS, `${name}.html`), 'utf8'))?.[1]
      expect(owl, name).toBeDefined()
      return owl!
    })
    const files = [...shown, ...OCCASIONS.map((o) => `owl-face-${o}.webp`)]
    expect(files.filter((f) => !existsSync(join(DOCS, f)))).toEqual([])
  })
})
