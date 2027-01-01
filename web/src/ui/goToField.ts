/**
 * Puts the cursor in the field [id] and brings it, with the message under it, to the middle of the screen. The focus
 * alone is not enough: some browsers stop the field under the top bar, or don't scroll to one that already has it.
 */
export function goToField(id: string): void {
  const field = document.getElementById(id)
  field?.focus()
  // Not in every browser the tests run in.
  field?.scrollIntoView?.({ block: 'center' })
}
