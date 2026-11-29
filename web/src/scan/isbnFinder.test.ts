import { describe, expect, it } from 'vitest'
import { findIsbn, isBookBarcode, isbnCheckOk } from './isbnFinder'

describe('finding an ISBN in read text', () => {
  it('readsAPrintedIsbn13WithHyphensOrSpaces', () => {
    expect(findIsbn('ISBN 978-972-0-04714-4')).toBe('9789720047144')
    // The price add-on printed after it doesn't get in the way.
    expect(findIsbn('I5BN 978 972 0 04714 4 5 99')).toBe('9789720047144')
  })

  it('readsAPrintedIsbn10WithAFinalX', () => {
    expect(findIsbn('ISBN 972-0-04714-3')).toBe('9720047143')
    expect(findIsbn('ISBN 0-8044-2957-x')).toBe('080442957X')
    // A letter O read where a zero is printed.
    expect(findIsbn('ISBN 972-O-04714-3')).toBe('9720047143')
  })

  it('aPartlyReadBarcodeNumberIsNoIsbn', () => {
    // 978-972-564494-2 with its first or last digit missed: no ISBN-10 is made out of what is left.
    expect(findIsbn('789725644942')).toBeNull()
    expect(findIsbn('978972564494')).toBeNull()
    expect(findIsbn('9 789896 66356')).toBeNull()
    expect(findIsbn('ISBN 789725644942')).toBeNull()
  })

  it('anIsbn10NeedsItsLabel', () => {
    expect(findIsbn('972-0-04714-3')).toBeNull()
    expect(findIsbn('ISBN: 972-0-04714-3')).toBe('9720047143')
    expect(findIsbn('1SBN 972-0-04714-3')).toBe('9720047143')
  })

  it('aWrongCheckDigitOrOtherNumbersAreNoIsbn', () => {
    expect(findIsbn('ISBN 978-972-0-04714-5')).toBeNull()
    expect(findIsbn('Preço € 12,90 · Tel. 21 123 4567')).toBeNull()
    expect(findIsbn('')).toBeNull()
  })

  it('onlyBookBarcodesCount', () => {
    expect(isBookBarcode('9789720047144')).toBe(true)
    expect(isBookBarcode('9789720047145')).toBe(false)
    expect(isBookBarcode('5601234567890')).toBe(false)
    expect(isBookBarcode('51299')).toBe(false)
  })

  it('checksBothLengths', () => {
    expect(isbnCheckOk('9789720047144')).toBe(true)
    expect(isbnCheckOk('9720047143')).toBe(true)
    expect(isbnCheckOk('080442957X')).toBe(true)
    expect(isbnCheckOk('9720047144')).toBe(false)
    expect(isbnCheckOk('12345')).toBe(false)
  })
})
