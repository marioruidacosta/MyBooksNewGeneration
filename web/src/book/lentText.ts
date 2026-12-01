import { formatDay } from '../text/dates'

/** "Lent to Ana since 3 Nov 2026" (without a day: "Lent to Ana"), as the app says it. */
export const lentText = (person: string, since: number | null): string =>
  since === null ? `Lent to ${person}` : `Lent to ${person} since ${formatDay(since)}`
