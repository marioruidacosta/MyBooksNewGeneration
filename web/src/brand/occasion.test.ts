import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import * as app from './occasion'

/** The website's copy (docs/occasion.js), a plain script: it puts the same functions on globalThis. */
// @ts-expect-error -- the website's plain script has no types; it is checked against the app's module below.
await import('../../../docs/occasion.js')
const site = (globalThis as unknown as { libravioOccasion: typeof app }).libravioOccasion

// The same table as the Android app's OccasionTest: the apps and the website dress the owl on the same days.
describe.each([['webapp', app], ['website', site]])('the occasion (%s)', (_, o) => {
  const on = (date: string, southern = false) => {
    const [y, m, d] = date.split('-').map(Number)
    return o.occasionOn(new Date(y, m - 1, d, 12), southern)
  }

  it('easterFollowsTheChurchCalendar', () => {
    for (const sunday of ['2000-04-23', '2019-04-21', '2024-03-31', '2025-04-20', '2026-04-05', '2027-03-28', '2038-04-25']) {
      const [y, m, d] = sunday.split('-').map(Number)
      expect(o.easterSunday(y)).toEqual({ month: m, day: d })
    }
  })

  it('specialDaysWinOverTheSeasons', () => {
    expect(on('2026-11-30')).toBe('autumn')
    expect(on('2026-12-01')).toBe('christmas')
    expect(on('2026-12-31', true)).toBe('christmas')
    expect(on('2027-01-01')).toBe('three-kings')
    expect(on('2027-01-06', true)).toBe('three-kings')
    expect(on('2027-01-07')).toBe('winter')
    expect(on('2026-02-13')).toBe('winter')
    expect(on('2026-02-14')).toBe('carnival')
    expect(on('2026-02-17', true)).toBe('carnival')
    expect(on('2026-02-18')).toBe('winter')
    expect(on('2026-04-02')).toBe('spring')
    expect(on('2026-04-03')).toBe('easter')
    expect(on('2026-04-06', true)).toBe('easter')
    expect(on('2026-04-07')).toBe('spring')
    expect(on('2025-03-01')).toBe('carnival')
    expect(on('2025-03-05')).toBe('spring')
  })

  it('seasonsFollowWholeMonthsAndFlipInTheSouth', () => {
    expect(on('2026-03-10')).toBe('spring')
    expect(on('2026-03-10', true)).toBe('autumn')
    expect(on('2026-06-01')).toBe('summer')
    expect(on('2026-06-01', true)).toBe('winter')
    expect(on('2026-08-31')).toBe('summer')
    expect(on('2026-09-01')).toBe('autumn')
    expect(on('2026-11-30', true)).toBe('spring')
    expect(on('2027-01-07', true)).toBe('summer')
  })

  it('theTimeZoneTellsTheHemisphere', () => {
    for (const zone of ['America/Sao_Paulo', 'America/Argentina/Buenos_Aires', 'Australia/Sydney', 'Pacific/Auckland',
      'Africa/Johannesburg', 'America/Santiago', 'Africa/Maputo', 'Indian/Mauritius']) {
      expect(o.isSouthernTimeZone(zone), zone).toBe(true)
    }
    for (const zone of ['Europe/Lisbon', 'Atlantic/Azores', 'America/New_York', 'Asia/Tokyo', 'UTC', '']) {
      expect(o.isSouthernTimeZone(zone), zone).toBe(false)
    }
  })
})

describe('the occasions', () => {
  it('eachOccasionHasItsGreeting', () => {
    expect(app.OCCASIONS.map((x) => [x, app.GREETING[x]])).toEqual([
      ['christmas', 'Merry Christmas, happy reading'],
      ['three-kings', "Happy Three Kings' Day"],
      ['carnival', 'Happy Carnival!'],
      ['easter', 'Happy Easter, happy reading'],
      ['winter', 'Cosy winter reading'],
      ['spring', 'Spring is here, happy reading'],
      ['summer', 'Happy summer reading'],
      ['autumn', 'Autumn reading weather'],
    ])
  })

  it('theWebsiteAndTheAndroidAppListTheSameZones', () => {
    expect(site.SOUTHERN_ZONES).toEqual(app.SOUTHERN_ZONES)
    expect(site.SOUTHERN_PREFIXES).toEqual(app.SOUTHERN_PREFIXES)
    const kotlin = readFileSync(join(__dirname, '..', '..', '..', 'shared/src/commonMain/kotlin/com/mcosta/mybooks/domain/Occasion.kt'), 'utf8')
    const list = (name: string) => [...(new RegExp(`${name} = (?:setOf|listOf)\\(([^)]*)\\)`).exec(kotlin)?.[1] ?? '').matchAll(/"([^"]+)"/g)].map((m) => m[1])
    expect(list('SOUTHERN_ZONES')).toEqual([...app.SOUTHERN_ZONES])
    expect(list('SOUTHERN_PREFIXES')).toEqual([...app.SOUTHERN_PREFIXES])
  })
})
