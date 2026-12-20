/** A mark and an item; the mark is decoration, so a screen reader says "apple fits" instead of "check mark apple". */
export function ItemLine({ fits, item }: { fits: boolean; item: string }) {
  return (
    <li className={`bs-chip ${fits ? 'bs-chip--yes' : 'bs-chip--no'}`} aria-label={`${item} ${fits ? 'fits' : 'does not fit'}`}>
      <span aria-hidden="true">{fits ? '✓' : '✗'}</span>
      <span aria-hidden="true">{item}</span>
    </li>
  )
}
