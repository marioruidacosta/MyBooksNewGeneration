import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DateField } from './DateField'

afterEach(() => {
  // @ts-expect-error restoring jsdom's lack of showPicker.
  delete HTMLInputElement.prototype.showPicker
})

describe('DateField calendar button', () => {
  it('theCalendarInputIsFocusedEvenWhenShowPickerDoesNothing', async () => {
    // Some browsers define showPicker and silently do nothing (as iOS Safari may); the native picker opens on focus.
    const showPicker = vi.fn()
    Object.defineProperty(HTMLInputElement.prototype, 'showPicker', { configurable: true, value: showPicker })
    render(<DateField label="Read on" value={null} onCommit={() => true} />)
    await userEvent.setup().click(screen.getByRole('button', { name: 'Pick a date for Read on' }))
    expect(showPicker).toHaveBeenCalled()
    expect(document.activeElement).toBe(document.querySelector('input[type="date"]'))
  })
  it('aTypoSaysHowToTypeIt', async () => {
    const save = vi.fn(() => true)
    const user = userEvent.setup({ delay: null })
    render(<DateField label="On" value={new Date(2026, 0, 2).getTime()} onCommit={save} />)
    const box = screen.getByLabelText('On')
    await user.clear(box)
    await user.type(box, '10/27/2026')
    await user.tab()
    expect(save).not.toHaveBeenCalled()
    expect(box).toHaveValue('02/01/2026')
    expect(screen.getByRole('alert')).toHaveTextContent('Type a date as dd/mm/yyyy')

    await user.type(box, '3')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
