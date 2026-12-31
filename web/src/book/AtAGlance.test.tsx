import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { bookOf } from '../test-books'
import { AtAGlance } from './AtAGlance'

describe('at a glance', () => {
  it('aBookBeingReadHasOnlyWhatIsNotInReading', () => {
    render(<AtAGlance book={bookOf({ title: 'Emma', status: 'READING', dateStarted: new Date(2026, 11, 2).getTime(), currentPage: 5, progressPercent: 3 })} />)
    expect(screen.getByRole('complementary')).toHaveTextContent(/^At a glance$/)
  })

  it('theDetailsAreOnlyWhatIsKnown', () => {
    render(<AtAGlance book={bookOf({ title: 'Emma', publishedYear: 1815, dateAdded: new Date(2026, 10, 7).getTime() })} details />)
    expect(screen.getByRole('complementary')).toHaveTextContent('At a glanceDetailsPublished1815Added7 Nov 2026')
  })
})
