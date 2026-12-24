import { fireEvent, render } from '@testing-library/react'
import { existsSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { OCCASIONS } from './occasion'
import { OwlPicture } from './OwlPicture'
import { owlSrc } from './owl'

const src = (c: HTMLElement) => c.querySelector('img')!.getAttribute('src')

describe('OwlPicture', () => {
  it('showsTheOutfitOfTheDay', () => {
    const { container } = render(<OwlPicture kind="face" occasion="christmas" size={32} />)
    expect(owlSrc('face', 'christmas')).toBe('/MyBooksNewGeneration/app/owl/face-christmas.webp')
    expect(src(container)).toBe(owlSrc('face', 'christmas'))
    const img = container.querySelector('img')!
    // Decoration: nothing for a screen reader to read.
    expect(img).toHaveAttribute('alt', '')
    expect([img.getAttribute('width'), img.getAttribute('height')]).toEqual(['32', '32'])
  })

  it('anOutfitThatFailsShowsThePlainOwl', () => {
    const { container } = render(<OwlPicture kind="reading" occasion="winter" />)
    fireEvent.error(container.querySelector('img')!)
    expect(src(container)).toBe(owlSrc('reading'))
  })

  it('aPlainOwlThatFailsIsNotAskedForAgain', () => {
    const { container } = render(<OwlPicture kind="face" occasion="winter" />)
    const img = container.querySelector('img')!
    fireEvent.error(img)
    fireEvent.error(img)
    expect(container.querySelector('img')).toBe(img)
    expect(src(container)).toBe(owlSrc('face'))
  })

  it('anotherOutfitIsTriedAfterAFailure', () => {
    const { container, rerender } = render(<OwlPicture kind="face" occasion="winter" />)
    fireEvent.error(container.querySelector('img')!)
    rerender(<OwlPicture kind="face" occasion="spring" />)
    expect(src(container)).toBe(owlSrc('face', 'spring'))
  })

  it('everyOwlHasItsPicture', () => {
    const file = (address: string) => resolve(process.cwd(), 'public', address.replace(import.meta.env.BASE_URL, ''))
    const all = (['face', 'reading'] as const).flatMap((kind) => [owlSrc(kind), ...OCCASIONS.map((o) => owlSrc(kind, o))])
    expect(all).toHaveLength(38)
    expect(all.filter((a) => !existsSync(file(a)))).toEqual([])
  })
})
