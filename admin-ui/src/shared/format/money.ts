import type { Money } from '@/shared/api/types'

const THOUSANDS_SEPARATOR = ' '
const DECIMAL_SEPARATOR = ','
const GROUP_SIZE = 3

/**
 * Formats a decimal string for display. Works on the string itself: amounts are never converted
 * to a JavaScript number, which would lose precision.
 */
export function formatMoney(amount: Money, currency: string | null): string {
  const negative = amount.startsWith('-')
  const [integerPart = '0', fractionPart] = amount.replace('-', '').split('.')
  const groups: string[] = []
  for (let end = integerPart.length; end > 0; end -= GROUP_SIZE) {
    groups.unshift(integerPart.slice(Math.max(0, end - GROUP_SIZE), end))
  }
  const fraction = fractionPart === undefined ? '' : `${DECIMAL_SEPARATOR}${fractionPart}`
  const sign = negative ? '−' : ''
  const suffix = currency === null || currency === '' ? '' : `${THOUSANDS_SEPARATOR}${currency}`
  return `${sign}${groups.join(THOUSANDS_SEPARATOR)}${fraction}${suffix}`
}
