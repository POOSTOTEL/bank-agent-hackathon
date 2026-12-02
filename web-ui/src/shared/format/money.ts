import type { Money } from '@/shared/api/types'

/** Narrow no-break space (U+202F) between digit groups: `10 000,00`. */
const GROUP_SEPARATOR = ' '
/** No-break space (U+00A0) before the currency: an amount never wraps away from it. */
const CURRENCY_SEPARATOR = ' '
const DECIMAL_SEPARATOR = ','
const GROUP_SIZE = 3
const MINOR_UNIT_DIGITS = 2
const MINUS_SIGN = '−'

interface AmountParts {
  sign: string
  integer: string
  fraction: string | undefined
}

function groupDigits(digits: string): string {
  const groups: string[] = []
  for (let end = digits.length; end > 0; end -= GROUP_SIZE) {
    groups.unshift(digits.slice(Math.max(0, end - GROUP_SIZE), end))
  }
  return groups.join(GROUP_SEPARATOR)
}

/** Works on the decimal string itself: amounts are never converted to a JavaScript number. */
function splitAmount(amount: Money): AmountParts {
  const negative = amount.startsWith('-')
  const [integerPart = '0', fraction] = amount.replace('-', '').split('.')
  return { sign: negative ? MINUS_SIGN : '', integer: groupDigits(integerPart), fraction }
}

/** Formats a decimal string for display, keeping the fraction digits as they came. */
export function formatMoney(amount: Money, currency: string | null): string {
  const { sign, integer, fraction } = splitAmount(amount)
  const fractionText = fraction === undefined ? '' : `${DECIMAL_SEPARATOR}${fraction}`
  const suffix = currency === null || currency === '' ? '' : `${CURRENCY_SEPARATOR}${currency}`
  return `${sign}${integer}${fractionText}${suffix}`
}

/** Amount without currency, always with kopecks: `500000` and `500000.0` both become `500 000,00`. */
export function formatAmount(amount: Money): string {
  const { sign, integer, fraction = '' } = splitAmount(amount)
  return `${sign}${integer}${DECIMAL_SEPARATOR}${fraction.padEnd(MINOR_UNIT_DIGITS, '0')}`
}

/** A piece of free text; `money` pieces are amounts with their currency, shown unbroken. */
export interface MoneyTextPart {
  text: string
  money: boolean
}

const SPACE = '[ \\u00A0\\u202F]'
const LETTER = 'A-Za-zА-Яа-яЁё'
/**
 * Currencies the model writes after an amount; longer spellings first so that `руб.` wins over `руб`.
 * Only these make a number an amount: without one it may be an УНП, a count or an identifier.
 */
const CURRENCIES = [
  'BYN',
  'USD',
  'EUR',
  'RUB',
  'CNY',
  'PLN',
  'бел\\.\\s?руб\\.',
  'белорусских рублей',
  'белорусского рубля',
  'белорусских рубля',
  'белорусский рубль',
  'российских рублей',
  'рублей',
  'рубля',
  'рубль',
  'руб\\.',
  'руб',
  'долларов',
  'доллара',
  'доллар',
  'евро',
].join('|')
/**
 * Before the amount: start of text or a character that cannot belong to a number, a date, an IBAN or
 * an identifier. Matched as a group rather than a lookbehind, which older iOS Safari cannot parse.
 */
const BOUNDARY = `(^|[^\\d.,\\-−/_${LETTER}])`
/** Integer in groups of three (`1 250`, `10 000`) or plain digits, then at most two fraction digits. */
const NUMBER = `([-−]?)(\\d{1,3}(?:${SPACE}\\d{3})+|\\d+)(?:[.,](\\d{1,2}))?`
/** The last group of an IBAN written in groups of four, such as `BY23 BPSB 3012 … 0010 BYN`: not an amount. */
const IBAN_GROUP_BEFORE = /[A-Z0-9]{4}\s$/
const MONEY_PATTERN = `${BOUNDARY}${NUMBER}${SPACE}?(${CURRENCIES})(?![${LETTER}\\d])`

/**
 * Splits text written by the model into plain parts and amounts. Only a number followed by a
 * currency is an amount; it is regrouped like `formatMoney` and keeps every digit it had.
 * Anything else, such as an УНП, an IBAN, a date or an identifier, stays exactly as written.
 */
export function splitMoneyText(text: string): MoneyTextPart[] {
  const parts: MoneyTextPart[] = []
  const pattern = new RegExp(MONEY_PATTERN, 'g')
  let plainStart = 0
  for (let match = pattern.exec(text); match !== null; match = pattern.exec(text)) {
    const [whole, boundary = '', sign = '', integer = '', fraction, currency = ''] = match
    const amountStart = match.index + boundary.length
    if (IBAN_GROUP_BEFORE.test(text.slice(Math.max(0, amountStart - 5), amountStart))) {
      continue
    }
    if (amountStart > plainStart) {
      parts.push({ text: text.slice(plainStart, amountStart), money: false })
    }
    const digits = integer.replace(new RegExp(SPACE, 'g'), '')
    const fractionText = fraction === undefined ? '' : `${DECIMAL_SEPARATOR}${fraction}`
    const signText = sign === '' ? '' : MINUS_SIGN
    parts.push({
      text: `${signText}${groupDigits(digits)}${fractionText}${CURRENCY_SEPARATOR}${currency.replace(/\s/g, CURRENCY_SEPARATOR)}`,
      money: true,
    })
    plainStart = match.index + whole.length
  }
  if (plainStart < text.length) {
    parts.push({ text: text.slice(plainStart), money: false })
  }
  return parts
}
