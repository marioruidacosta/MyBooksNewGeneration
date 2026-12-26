import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { bookOf } from '../test-books'
import { SeriesSection } from './SeriesSection'

const dune = (id: string, title: string, seriesNumber: string | null) => bookOf({ id, title, authors: 'Frank Herbert', series: 'Dune', seriesNumber })
const books = [dune('4', 'God Emperor of Dune', '4'), dune('1', 'Dune', '1'), dune('2', 'Dune Messiah', '2')]

describe('SeriesSection', () => {
  it('listsTheSeriesAndAddsItsMissingBook', async () => {
    const onOpenBook = vi.fn()
    const onAdd = vi.fn()
    const user = userEvent.setup()
    render(<SeriesSection book={books[1]} books={books} onOpenBook={onOpenBook} onAdd={onAdd} />)
    expect(screen.getByText('Book 1 of Dune')).toBeTruthy()
    expect(screen.getAllByRole('listitem').map((li) => li.textContent)).toEqual(['#1DuneTo read', '#2Dune MessiahTo read', '#4God Emperor of DuneTo read'])
    await user.click(screen.getByRole('button', { name: /God Emperor/ }))
    expect(onOpenBook).toHaveBeenCalledWith('4')
    expect(screen.getByText('Missing: 3')).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Add it' }))
    expect(onAdd).toHaveBeenCalledWith({ series: 'Dune', seriesNumber: '3', authors: 'Frank Herbert' })
  })

  it('severalMissingNamesNoNumberAndNoneSaysNothing', async () => {
    const onAdd = vi.fn()
    const { rerender } = render(<SeriesSection book={books[0]} books={[books[0]]} onAdd={onAdd} />)
    expect(screen.getByText('Missing: 1 to 3')).toBeTruthy()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Add one' }))
    expect(onAdd).toHaveBeenCalledWith({ series: 'Dune', authors: 'Frank Herbert' })
    rerender(<SeriesSection book={books[1]} books={[books[1], books[2]]} onAdd={onAdd} />)
    expect(screen.queryByText(/Missing/)).toBeNull()
    rerender(<SeriesSection book={bookOf({ id: 'x' })} books={books} onAdd={onAdd} />)
    expect(screen.queryByRole('heading', { name: 'Series' })).toBeNull()
  })
})
