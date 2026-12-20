import { fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { ConfirmDialog } from './ConfirmDialog'

function Opener({ busy = false, onConfirm = () => {} }: { busy?: boolean; onConfirm?: () => void }) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>Open</button>
      {open && (
        <ConfirmDialog
          title="Delete it?"
          body="It cannot be undone."
          confirmLabel="Delete"
          danger
          busy={busy}
          onCancel={() => setOpen(false)}
          onConfirm={() => {
            setOpen(false)
            onConfirm()
          }}
        />
      )}
    </>
  )
}

function open(props: { busy?: boolean; onConfirm?: () => void } = {}) {
  render(<Opener {...props} />)
  const opener = screen.getByRole('button', { name: 'Open' })
  opener.focus()
  fireEvent.click(opener)
  return opener
}

describe('ConfirmDialog', () => {
  it('is a labelled modal dialog with focus on Cancel', () => {
    open()
    const dialog = screen.getByRole('dialog', { name: 'Delete it?' })
    expect(dialog).toHaveAttribute('aria-modal', 'true')
    expect(dialog).toHaveAccessibleDescription('It cannot be undone.')
    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus()
  })

  it('Escape cancels and gives focus back to the opener', () => {
    const opener = open()
    fireEvent.keyDown(document.activeElement!, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(opener).toHaveFocus()
  })

  it('Cancel gives focus back to the opener', () => {
    const opener = open()
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(opener).toHaveFocus()
  })

  it('keeps Tab inside the dialog', () => {
    open()
    const cancel = screen.getByRole('button', { name: 'Cancel' })
    const confirm = screen.getByRole('button', { name: 'Delete' })
    confirm.focus()
    fireEvent.keyDown(confirm, { key: 'Tab' })
    expect(cancel).toHaveFocus()
    fireEvent.keyDown(cancel, { key: 'Tab', shiftKey: true })
    expect(confirm).toHaveFocus()
    screen.getByRole('button', { name: 'Open' }).focus()
    fireEvent.keyDown(document.activeElement!, { key: 'Tab' })
    expect(cancel).toHaveFocus()
  })

  it('confirm runs the action', () => {
    const onConfirm = vi.fn()
    open({ onConfirm })
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }))
    expect(onConfirm).toHaveBeenCalledTimes(1)
  })

  it('confirm is disabled while busy', () => {
    const onConfirm = vi.fn()
    open({ busy: true, onConfirm })
    const confirm = screen.getByRole('button', { name: 'Delete' })
    expect(confirm).toBeDisabled()
    fireEvent.click(confirm)
    expect(onConfirm).not.toHaveBeenCalled()
  })

  it('a danger confirm uses the filled danger style', () => {
    open()
    expect(screen.getByRole('button', { name: 'Delete' })).toHaveClass('btn', 'btn-danger')
    expect(screen.getByRole('button', { name: 'Delete' })).not.toHaveClass('btn-outline')
  })
})
