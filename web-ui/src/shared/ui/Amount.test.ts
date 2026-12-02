import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import Amount from './Amount.vue'

const NBSP = String.fromCharCode(0xa0)
const GROUP = String.fromCharCode(0x202f)

describe('Amount', () => {
  it('amountFormatsDecimalStringWithoutFloat', () => {
    const large = mount(Amount, { props: { value: '500000.00', currency: 'BYN' } })
    const negative = mount(Amount, { props: { value: '-1535.5', currency: 'BYN' } })
    const beyondFloat = mount(Amount, { props: { value: '12345678901234567.89', currency: 'USD' } })

    expect(large.get('[data-test="amount-value"]').text()).toBe(`500${GROUP}000,00`)
    expect(large.get('[data-test="amount-currency"]').text()).toBe('BYN')
    expect(large.text()).toBe(`500${GROUP}000,00${NBSP}BYN`)
    expect(negative.get('[data-test="amount-value"]').text()).toBe(`−1${GROUP}535,50`)
    expect(beyondFloat.get('[data-test="amount-value"]').text()).toBe(
      `12${GROUP}345${GROUP}678${GROUP}901${GROUP}234${GROUP}567,89`,
    )
  })

  it('showsWholeAmountWithZeroKopecksAndOmitsEmptyCurrency', () => {
    const whole = mount(Amount, { props: { value: '7', currency: '' } })

    expect(whole.get('[data-test="amount-value"]').text()).toBe('7,00')
    expect(whole.find('[data-test="amount-currency"]').exists()).toBe(false)
  })
})
