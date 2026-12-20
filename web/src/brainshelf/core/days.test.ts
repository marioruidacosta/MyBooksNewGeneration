import { describe, expect, it } from 'vitest'
import { nextSetAt, pastDays, revealAt, todayUtc, weekdayLabel } from './days'

const at = (iso: string) => new Date(iso)

describe('days', () => {
  it('today is utc', () => {
    // 23:30 the day before at UTC-2
    expect(todayUtc(at('2026-12-15T01:30:00Z'))).toBe('2026-12-15')
  })

  it('next set at midnight utc', () => {
    expect(nextSetAt(at('2026-12-15T23:59:59Z'))).toEqual(at('2026-12-16T00:00:00Z'))
  })

  it('nextSetAt is 00:00 UTC tomorrow even at 23:59:59.999 UTC', () => {
    expect(nextSetAt(at('2026-12-15T23:59:59.999Z'))).toEqual(at('2026-12-16T00:00:00Z'))
  })

  it('past days stop at the first day', () => {
    expect(pastDays('2026-12-14')).toEqual(['2026-12-13', '2026-12-12'])
  })

  it('no past days on the first day', () => {
    expect(pastDays('2026-12-12')).toEqual([])
  })

  it('give-up answer appears at ten past midnight utc', () => {
    expect(revealAt('2026-12-14')).toEqual(at('2026-12-15T00:10:00Z'))
  })

  it('rollover crosses a month and a year boundary', () => {
    expect(nextSetAt(at('2026-12-31T23:59:59Z'))).toEqual(at('2027-01-01T00:00:00Z'))
    expect(nextSetAt(at('2027-02-28T12:00:00Z'))).toEqual(at('2027-03-01T00:00:00Z'))
    expect(revealAt('2026-12-31')).toEqual(at('2027-01-01T00:10:00Z'))
    expect(revealAt('2027-02-28')).toEqual(at('2027-03-01T00:10:00Z'))
  })

  it('weekday label is english', () => {
    expect(weekdayLabel('2026-12-12')).toBe('Saturday')
    expect(weekdayLabel('2026-12-14')).toBe('Monday')
  })

  it.each(['America/Sao_Paulo', 'Pacific/Kiritimati', 'Asia/Kolkata'])('gives the same answers on a device in %s', (zone) => {
    const saved = process.env.TZ
    process.env.TZ = zone
    try {
      // The zone took effect: the device clock is not on UTC.
      expect(at('2026-12-14T23:30:00Z').getTimezoneOffset()).not.toBe(0)
      expect(todayUtc(at('2026-12-14T23:30:00Z'))).toBe('2026-12-14')
      expect(todayUtc(at('2026-12-15T00:30:00Z'))).toBe('2026-12-15')
      expect(nextSetAt(at('2026-12-14T23:30:00Z'))).toEqual(at('2026-12-15T00:00:00Z'))
      expect(pastDays('2026-12-14')).toEqual(['2026-12-13', '2026-12-12'])
      expect(revealAt('2026-12-14')).toEqual(at('2026-12-15T00:10:00Z'))
      expect(weekdayLabel('2026-12-14')).toBe('Monday')
    } finally {
      if (saved === undefined) delete process.env.TZ
      else process.env.TZ = saved
    }
  })
})
