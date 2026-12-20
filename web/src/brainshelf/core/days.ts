/** Day maths. The day always changes at 00:00 UTC, whatever the device's zone. */
export const FIRST_DAY = '2026-12-12'

const DAY_MS = 24 * 60 * 60 * 1000

const dayStart = (date: string): number => Date.parse(`${date}T00:00:00Z`)

/** `YYYY-MM-DD` of [now] in UTC. */
export function todayUtc(now: Date): string {
  return now.toISOString().slice(0, 10)
}

/** 00:00 UTC tomorrow. */
export function nextSetAt(now: Date): Date {
  return new Date(dayStart(todayUtc(now)) + DAY_MS)
}

/** Yesterday back to FIRST_DAY, newest first. */
export function pastDays(today: string): string[] {
  const first = dayStart(FIRST_DAY)
  const days: string[] = []
  for (let d = dayStart(today) - DAY_MS; d >= first; d -= DAY_MS) {
    days.push(new Date(d).toISOString().slice(0, 10))
  }
  return days
}

/** When a give-up answer appears: 00:10 UTC the day after [date]. */
export function revealAt(date: string): Date {
  return new Date(dayStart(date) + DAY_MS + 10 * 60 * 1000)
}

export function weekdayLabel(date: string): string {
  return new Date(dayStart(date)).toLocaleDateString('en-US', { weekday: 'long', timeZone: 'UTC' })
}
