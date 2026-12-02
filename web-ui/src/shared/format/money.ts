import type { Money } from '@/shared/api/types'

/** No-break space: an amount never wraps inside itself. */
const THOUSANDS_SEPARATOR = ' '
const DECIMAL_SEPARATOR = ','
const GROUP_SIZE = 3
const MINOR_UNIT_DIGITS = 2
const MINUS_SIGN = '−'

interface AmountParts {
  sign: string
  integer: string
  fraction: string | undefined
}

/** Works on the decimal string itself: amounts are never converted to a JavaScript number. */
function splitAmount(amount: Money): AmountParts {
  const negative = amount.startsWith('-')
  const [integerPart = '0', fraction] = amount.replace('-', '').split('.')
  const groups: string[] = []
  for (let end = integerPart.length; end > 0; end -= GROUP_SIZE) {
    groups.unshift(integerPart.slice(Math.max(0, end - GROUP_SIZE), end))
  }
  return { sign: negative ? MINUS_SIGN : '', integer: groups.join(THOUSANDS_SEPARATOR), fraction }
}

/** Formats a decimal string for display, keeping the fraction digits as they came. */
export function formatMoney(amount: Money, currency: string | null): string {
  const { sign, integer, fraction } = splitAmount(amount)
  const fractionText = fraction === undefined ? '' : `${DECIMAL_SEPARATOR}${fraction}`
  const suffix = currency === null || currency === '' ? '' : `${THOUSANDS_SEPARATOR}${currency}`
  return `${sign}${integer}${fractionText}${suffix}`
}

/** Amount without currency, always with kopecks: `500000` and `500000.0` both become `500 000,00`. */
export function formatAmount(amount: Money): string {
  const { sign, integer, fraction = '' } = splitAmount(amount)
  return `${sign}${integer}${DECIMAL_SEPARATOR}${fraction.padEnd(MINOR_UNIT_DIGITS, '0')}`
}
