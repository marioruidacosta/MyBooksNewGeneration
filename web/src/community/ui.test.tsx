import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { Dialog } from './ui'

describe('Dialog', () => {
  // The app bar's backdrop-filter makes it the box for fixed children: a dialog inside it covered only the bar.
  it('opensOverTheWholeWindowEvenFromTheAppBar', () => {
    render(<header className="app-bar"><Dialog title="Hello" onClose={vi.fn()}><p>Body</p></Dialog></header>)
    const dialog = screen.getByRole('dialog', { name: 'Hello' })
    expect(dialog.closest('.app-bar')).toBeNull()
    expect(dialog.parentElement?.parentElement).toBe(document.body)
  })
})
