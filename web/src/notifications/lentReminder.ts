import type { LibraryStore } from '../sync/store'

/** After how many days the bell asks about a lent book: a library pref, as the app's LoanReminder. */
export const LENT_REMINDER = 'loans.remindAfter'

/** What is offered; null: never. */
export const LENT_CHOICES: (number | null)[] = [30, 60, 90, null]

export function lentDays(store: Pick<LibraryStore, 'pref'>): number | null {
  const value = store.pref(LENT_REMINDER)
  if (value === 'never') return null
  const days = Number(value)
  return LENT_CHOICES.includes(days) ? days : 30
}

export const setLentDays = (store: Pick<LibraryStore, 'setPref'>, days: number | null) => {
  store.setPref(LENT_REMINDER, days === null ? 'never' : String(days))
}
