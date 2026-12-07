import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { OWL_FACE_SVG } from './owl'

const DOCS = join(__dirname, '..', '..', '..', 'docs')

describe('the website', () => {
  it('showsTheOwlFaceLeftOfItsName', () => {
    const page = readFileSync(join(DOCS, 'index.html'), 'utf8')
    expect(page).toMatch(/<h1 class="brand"><img src="owl-face\.svg" alt="" width="\d+" height="\d+" data-seasonal>Libravio<\/h1>/)
    // occasion.js dresses it for the day; without scripts it stays the plain face.
    expect(page).toContain('<script src="occasion.js" defer></script>')
    expect(readFileSync(join(DOCS, 'owl-face.svg'), 'utf8').trim()).toBe(OWL_FACE_SVG)
  })
})
