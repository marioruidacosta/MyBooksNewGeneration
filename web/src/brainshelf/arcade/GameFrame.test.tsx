import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { puzzle } from '../test-fakes'
import { BackLinkContext } from './backLink'
import { GameFrame } from './GameFrame'

describe('GameFrame', () => {
  it('GameFrame exposes lives and pot as text', () => {
    render(
      <GameFrame kind="glyph" puzzle={puzzle('glyph')} lives={{ left: 3, total: 5, label: '3 of 5 tries left' }} pot={80}>
        <p>inside</p>
      </GameFrame>,
    )
    expect(screen.getByText('3 of 5 tries left')).toBeInTheDocument()
    expect(screen.getByText('80 points possible')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: 'Glyph' })).toBeInTheDocument()
    expect(screen.getByText('inside')).toBeInTheDocument()
  })

  it('shows the Back link given by the route and no lives row when there are none', () => {
    const { container } = render(
      <BackLinkContext.Provider value={<a href="/brainshelf">Back</a>}>
        <GameFrame kind="bridge" puzzle={puzzle('bridge')} lives={null} pot={100} />
      </BackLinkContext.Provider>,
    )
    expect(screen.getByRole('link', { name: 'Back' })).toBeInTheDocument()
    expect(container.querySelector('.bs-lives')).toBeNull()
  })
})
