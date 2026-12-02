import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import { h } from 'vue'

import MoneyText from './MoneyText.vue'

describe('MoneyText', () => {
  it('wrapsEachAmountWithCurrencyInOneUnbreakableFragment', () => {
    const wrapper = mount(() =>
      h('p', [h(MoneyText, { text: 'УНП 190000001: оплачено 10000.00 BYN и 5 USD.' })]),
    )

    const amounts = wrapper.findAll('[data-test="money"]')
    expect(amounts.map((amount) => amount.text())).toEqual(['10 000,00 BYN', '5 USD'])
    expect(amounts[0]?.classes()).toContain('money-text__amount')
    expect(wrapper.text()).toBe('УНП 190000001: оплачено 10 000,00 BYN и 5 USD.')
  })
})
