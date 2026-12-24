import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { afterEach, describe, expect, it, vi } from 'vitest'
import * as app from './occasion'

/** The website's copy (docs/occasion.js), a plain script: it puts the same functions on globalThis. */
// @ts-expect-error -- the website's plain script has no types; it is checked against the app's module below.
await import('../../../docs/occasion.js')
const site = (globalThis as unknown as { libravioOccasion: typeof app }).libravioOccasion

describe('the public pages', () => {
  afterEach(() => { document.body.innerHTML = '' })

  it('thePublicPagesOwlFallsBackToThePlainOne', async () => {
    document.body.innerHTML = '<img src="owl-face.webp" alt="" data-seasonal>'
    const owl = document.querySelector('img')!
    vi.resetModules()
    // @ts-expect-error -- as above: a plain script, run again now that the page has an owl.
    await import('../../../docs/occasion.js')
    expect(owl.getAttribute('src')).toBe(`owl-face-${app.currentOccasion()}.webp`)
    owl.dispatchEvent(new Event('error'))
    expect(owl.getAttribute('src')).toBe('owl-face.webp')
    // The plain one missing too: left alone, not asked for over and over.
    owl.setAttribute('src', 'untouched')
    owl.dispatchEvent(new Event('error'))
    expect(owl.getAttribute('src')).toBe('untouched')
  })
})

// The same table as the Android app's OccasionTest: the apps and the website dress the owl on the same days.
describe.each([['webapp', app], ['website', site]])('the occasion (%s)', (_, o) => {
  const on = (date: string, southern = false, portugal = false) => {
    const [y, m, d] = date.split('-').map(Number)
    return o.occasionOn(new Date(y, m - 1, d, 12), southern, portugal)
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
    expect(on('2026-12-30', true)).toBe('christmas')
    expect(on('2027-01-02')).toBe('three-kings')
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

  it('theNewYearIsEverywhere', () => {
    expect(on('2026-12-30')).toBe('christmas')
    expect(on('2026-12-31')).toBe('new-year')
    expect(on('2026-12-31', false, true)).toBe('new-year')
    expect(on('2027-01-01', true)).toBe('new-year')
    expect(on('2027-01-02')).toBe('three-kings')
  })

  it('portugueseHolidaysOnlyInPortugal', () => {
    const days: [string, string][] = [
      ['2026-04-25', 'freedom-day'], ['2026-05-01', 'workers-day'], ['2026-06-04', 'corpus-christi'],
      ['2027-05-27', 'corpus-christi'], ['2026-06-10', 'portugal-day'], ['2026-08-15', 'assumption'],
      ['2026-10-05', 'republic-day'], ['2026-11-01', 'all-saints'], ['2026-12-01', 'restoration-day'],
      ['2026-12-08', 'immaculate-conception'],
    ]
    for (const [date, occasion] of days) expect(on(date, false, true), date).toBe(occasion)
    expect(on('2026-12-02', false, true)).toBe('christmas')
    expect(on('2026-12-09', false, true)).toBe('christmas')
    expect(on('2026-06-05', false, true)).toBe('summer')
    expect(on('2026-04-25')).toBe('spring')
    expect(on('2026-06-04')).toBe('summer')
    expect(on('2026-12-08')).toBe('christmas')
    expect(on('2038-04-25', false, true)).toBe('easter')
    expect(on('2004-06-10', false, true)).toBe('portugal-day')
  })

  it('theTimeZoneTellsPortugal', () => {
    for (const zone of ['Europe/Lisbon', 'Atlantic/Madeira', 'Atlantic/Azores']) expect(o.isPortugueseTimeZone(zone), zone).toBe(true)
    for (const zone of ['Europe/Madrid', 'America/Sao_Paulo', 'Atlantic/Canary', 'UTC', '']) {
      expect(o.isPortugueseTimeZone(zone), zone).toBe(false)
    }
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
      ['three-kings', "Happy Three Kings' Day, happy reading"],
      ['carnival', 'Happy Carnival, happy reading'],
      ['easter', 'Happy Easter, happy reading'],
      ['winter', 'Cosy winter reading'],
      ['spring', 'Spring is here, happy reading'],
      ['summer', 'Happy summer reading'],
      ['autumn', 'Autumn reading weather'],
      ['new-year', 'Happy New Year, happy reading'],
      ['freedom-day', 'Happy Freedom Day, happy reading'],
      ['workers-day', "Happy Workers' Day, happy reading"],
      ['corpus-christi', 'Happy Corpus Christi, happy reading'],
      ['portugal-day', 'Happy Portugal Day, happy reading'],
      ['assumption', 'Happy Assumption Day, happy reading'],
      ['republic-day', 'Happy Republic Day, happy reading'],
      ['all-saints', "All Saints' Day"],
      ['restoration-day', 'Happy Restoration Day, happy reading'],
      ['immaculate-conception', 'Immaculate Conception Day'],
    ])
  })

  it('theWebsiteAndTheAndroidAppListTheSameZones', () => {
    expect(site.SOUTHERN_ZONES).toEqual(app.SOUTHERN_ZONES)
    expect(site.SOUTHERN_PREFIXES).toEqual(app.SOUTHERN_PREFIXES)
    expect(site.PORTUGUESE_ZONES).toEqual(app.PORTUGUESE_ZONES)
    expect(site.OCCASIONS).toEqual(app.OCCASIONS)
    const kotlin = readFileSync(join(__dirname, '..', '..', '..', 'shared/src/commonMain/kotlin/com/mcosta/mybooks/domain/Occasion.kt'), 'utf8')
    const list = (name: string) => [...(new RegExp(`${name} = (?:setOf|listOf)\\(([^)]*)\\)`).exec(kotlin)?.[1] ?? '').matchAll(/"([^"]+)"/g)].map((m) => m[1])
    expect(list('SOUTHERN_ZONES')).toEqual([...app.SOUTHERN_ZONES])
    expect(list('SOUTHERN_PREFIXES')).toEqual([...app.SOUTHERN_PREFIXES])
    expect(list('PORTUGUESE_ZONES')).toEqual([...app.PORTUGUESE_ZONES])
  })
})
