import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { GeneratedCover } from './generated'
import { longestWord } from './longestWord'

describe('a drawn cover', () => {
  it('theLongestWordIsMeasuredByItsLettersWidths', () => {
    expect(longestWord('Mar')).toBeGreaterThan(longestWord('til'))
    expect(longestWord('A casa das sombras')).toBe(longestWord('sombras'))
    // A line may end after a hyphen.
    expect(longestWord('Pós-modernidade')).toBe(longestWord('modernidade'))
    expect(longestWord('')).toBe(1)
  })

  it('theCoverSaysHowLongItsLongestWordIsSoThatItsTypeFits', () => {
    const { container } = render(<GeneratedCover title="Responsabilidade civil" authors="Ana" />)
    const title = container.querySelector<HTMLElement>('.generated-cover__title')!
    expect(Number(title.style.getPropertyValue('--longest'))).toBe(longestWord('Responsabilidade'))
  })
})
