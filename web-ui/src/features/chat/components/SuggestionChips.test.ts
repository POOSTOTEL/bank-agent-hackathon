import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import { ru } from '@/shared/i18n/ru'

import SuggestionChips from './SuggestionChips.vue'

describe('SuggestionChips', () => {
  it('suggestionChipsSendPickedText', async () => {
    const chips = mount(SuggestionChips, { props: { suggestions: ru.chat.suggestions } })

    const buttons = chips.findAll('[data-test="suggestion"]')
    expect(buttons.map((button) => button.text())).toEqual([
      'Когда я последний раз платил Альфе?',
      'Повтори последний платёж',
      'Хватит ли денег до конца месяца?',
      'Сколько у меня на счетах?',
    ])

    await buttons[2]?.trigger('click')

    expect(chips.emitted('pick')).toEqual([['Хватит ли денег до конца месяца?']])
  })
})
