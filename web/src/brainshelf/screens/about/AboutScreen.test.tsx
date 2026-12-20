import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { AboutScreen } from './AboutScreen'

describe('AboutScreen', () => {
  it('about credits the book sources', () => {
    render(<AboutScreen />)
    expect(screen.getByText(/Wikidata \(CC0\)/)).toBeInTheDocument()
    expect(screen.getByText(/Project Gutenberg/)).toBeInTheDocument()
  })

  it('explains all five puzzles', () => {
    render(<AboutScreen />)
    for (const name of ['Secret Rule', 'Glyph', 'Bridge', 'First Line', 'Shelf Order']) {
      expect(screen.getByRole('heading', { name })).toBeInTheDocument()
    }
  })

  it('hasNoLinksOrSignInNotesFromTheOldBrainshelfSite', () => {
    render(<AboutScreen />)
    // Inside Libravio: Libravio's sign-in, privacy and account deletion apply.
    expect(screen.queryAllByRole('link')).toEqual([])
    expect(screen.queryByText(/sign-in/i)).toBeNull()
    expect(screen.queryByText(/LDNOOBW|nsfw_model/)).toBeNull()
  })

  it('About describes Books Quiz and its timer', () => {
    render(<AboutScreen />)
    const quiz = screen.getByRole('heading', { name: 'Books Quiz' }).closest('section')!
    expect(quiz).toHaveTextContent(/20 seconds/)
    expect(quiz).toHaveTextContent(/50:50/)
    expect(quiz).toHaveClass('bs-panel')
  })
})
