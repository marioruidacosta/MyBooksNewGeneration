import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { bookOf } from '../test-books'
import { AtAGlance } from './AtAGlance'

describe('at a glance', () => {
  it('stampsTheDayABookWasStarted', () => {
    const { container, rerender } = render(<AtAGlance book={bookOf({ title: 'Emma', status: 'READING', dateStarted: new Date(2026, 11, 2).getTime() })} />)
    // Only a drawing (Card Catalogue shows it): the date is already read out in its row.
    const stamp = container.querySelector('.stamp')
    expect(stamp).toHaveTextContent('Started2 Dec 2026')
    expect(stamp).toHaveAttribute('aria-hidden', 'true')
    expect(screen.getAllByText('2 Dec 2026')).toHaveLength(2)
    rerender(<AtAGlance book={bookOf({ title: 'Emma', status: 'TO_READ' })} />)
    expect(container.querySelector('.stamp')).toBeNull()
  })
})
