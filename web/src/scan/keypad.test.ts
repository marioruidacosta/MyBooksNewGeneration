import { describe, expect, it } from 'vitest'
import { grouped, press, verdict, type Keypad } from './keypad'

const typed = (keys: Parameters<typeof press>[1][], from: Keypad = { digits: '' }) => keys.reduce(press, from)

describe('the ISBN keypad', () => {
  it('thePrefixFillsInOneTapAndReplacesAnother', () => {
    expect(press({ digits: '' }, { prefix: '978' }).digits).toBe('978')
    expect(press({ digits: '979123' }, { prefix: '978' }).digits).toBe('978123')
    expect(press({ digits: '972' }, { prefix: '978' }).digits).toBe('978972')
  })

  it('xOnlyAsTheLastOfTenCharacters', () => {
    expect(press({ digits: '978' }, 'X').digits).toBe('978')
    expect(press({ digits: '080442957' }, 'X').digits).toBe('080442957X')
    expect(press({ digits: '080442957X' }, '1').digits).toBe('080442957X')
  })

  it('stopsAtThirteenAndGoesBack', () => {
    expect(press({ digits: '9789720047144' }, '1').digits).toBe('9789720047144')
    expect(press({ digits: '978' }, 'back').digits).toBe('97')
    expect(press({ digits: '' }, 'back').digits).toBe('')
  })

  it('showsTheNumberInGroups', () => {
    expect(grouped({ digits: '9789720047144' })).toBe('978 972 004714 4')
    expect(grouped({ digits: '97897200' })).toBe('978 972 00')
    expect(grouped({ digits: '9720047143' })).toBe('9 720 04714 3')
  })

  it('saysWhenTheNumberIsRightOrWrong', () => {
    expect(verdict({ digits: '9789720047144' })).toBe('right')
    expect(verdict({ digits: '9789720047145' })).toBe('wrong')
    expect(verdict({ digits: '97897200' })).toBe('typing')
    expect(verdict({ digits: '9720047143' })).toBe('right')
    expect(verdict({ digits: '9720047144' })).toBe('wrong')
    // Ten digits starting 978 are on their way to thirteen.
    expect(verdict({ digits: '9789720047' })).toBe('typing')
    expect(verdict(typed([{ prefix: '978' }, '9', '7', '2', '0', '0', '4', '7', '1', '4', '4']))).toBe('right')
  })
})
