import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it } from 'vitest'

import { ru } from '@/shared/i18n/ru'
import { message, step } from '@/test/fixtures'

import AgentMessage from './AgentMessage.vue'

const BALANCE_SOURCE = {
  type: 'ACCOUNT_BALANCE' as const,
  api: 'GET /accounts/{account}/balance',
  entityId: 'BY20ALFA30132000000000000001',
  reference: null,
}

/** Formatted values use no-break spaces; the checks compare words, not the kind of space. */
function spaced(text: string | undefined): string {
  return (text ?? '').replace(/\s/g, ' ')
}

describe('AgentMessage', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })

  it('separatesFactsWithSourcesAssumptionsAndGaps', () => {
    const wrapper = mount(AgentMessage, {
      props: {
        retryAllowed: true,
        message: message({
          text: 'На счёте 1 250,50 BYN.',
          facts: [
            { text: 'Остаток 1250.50 BYN', stepId: 'step-1', sources: [BALANCE_SOURCE] },
            { text: 'Без источника', stepId: 'step-1', sources: [] },
          ],
          assumptions: [{ text: 'Платежи не изменятся', basis: 'История за 3 месяца', caveat: 'Без учёта налогов' }],
          gaps: [{ text: 'Нет данных о поступлениях', impact: 'Прогноз может быть занижен' }],
        }),
      },
    })

    const facts = wrapper.get('[data-test="facts"]')
    expect(facts.text()).toContain(ru.answer.facts)
    expect(facts.findAll('[data-test="fact"]')).toHaveLength(2)
    expect(facts.text()).toContain('BY20ALFA30132000000000000001')
    expect(facts.text()).toContain('GET /accounts/{account}/balance')
    expect(facts.findAll('[data-test="fact"]')[1]?.text()).toContain(ru.answer.noSource)
    const assumptions = wrapper.get('[data-test="assumptions"]').text()
    expect(assumptions).toContain(ru.answer.assumptions)
    expect(assumptions).toContain('Платежи не изменятся')
    expect(assumptions).toContain('История за 3 месяца')
    expect(assumptions).toContain('Без учёта налогов')
    const gaps = wrapper.get('[data-test="gaps"]').text()
    expect(gaps).toContain(ru.answer.gaps)
    expect(gaps).toContain('Нет данных о поступлениях')
    expect(gaps).toContain('Прогноз может быть занижен')
  })

  it('hidesBasisBlocksThatAreEmpty', () => {
    const wrapper = mount(AgentMessage, { props: { retryAllowed: true, message: message() } })

    expect(wrapper.find('[data-test="facts"]').exists()).toBe(false)
    expect(wrapper.find('[data-test="assumptions"]').exists()).toBe(false)
    expect(wrapper.find('[data-test="gaps"]').exists()).toBe(false)
    expect(wrapper.find('[data-test="steps"]').exists()).toBe(false)
  })

  it('collapsesAssistantStepsIntoOneRowThatExpandsInOrder', async () => {
    const wrapper = mount(AgentMessage, {
      props: {
        retryAllowed: true,
        message: message({
          steps: [
            step({ stepId: 'step-0', number: 0, type: 'TEXT_NORMALIZATION', tool: null, summary: 'Разбор' }),
            step({
              arguments: { account: 'BY20ALFA30132000000000000001' },
              summary: 'Получены остатки по счетам (2), итог: 1250.50 BYN',
              sources: [BALANCE_SOURCE],
            }),
            step({
              stepId: 'step-2',
              number: 2,
              tool: 'find_payments',
              summary: null,
              status: 'FAILED',
              durationMs: 2350,
              error: { code: 'BANK_UNAVAILABLE', message: 'Банк не ответил.', retryable: true, details: {} },
            }),
            step({ stepId: 'step-3', number: 3, type: 'FINAL_ANSWER', tool: null, summary: 'Ответ' }),
          ],
        }),
      },
    })

    const toggle = wrapper.get('[data-test="steps-toggle"]')
    expect(toggle.element.tagName).toBe('BUTTON')
    expect(spaced(toggle.text())).toBe(`${ru.steps.title} · 2`)
    expect(toggle.attributes('aria-expanded')).toBe('false')
    const list = wrapper.get('[data-test="steps-list"]')
    expect(toggle.attributes('aria-controls')).toBe(list.attributes('id'))
    expect((list.element as HTMLElement).style.display).toBe('none')

    await toggle.trigger('click')

    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect((list.element as HTMLElement).style.display).toBe('')
    const [first, second] = list.findAll('[data-test="step"]')
    expect(first?.get('[data-test="step-title"]').text()).toBe(ru.steps.tool.get_balances.done)
    expect(spaced(first?.get('[data-test="step-result"]').text())).toBe(
      'Получены остатки по счетам (2), итог: 1 250,50 BYN',
    )
    expect(first?.text()).toContain('BY20ALFA30132000000000000001')
    expect(second?.get('[data-test="step-title"]').text()).toBe(ru.steps.tool.find_payments.failed)
    expect(second?.get('[data-test="step-result"]').text()).toBe('Банк не ответил.')
    expect(second?.find('[data-test="step-stopped"]').exists()).toBe(true)

    // Internals stay in the admin panel.
    const shown = wrapper.get('[data-test="steps"]').text()
    for (const internal of ['get_balances', 'find_payments', 'GET /accounts', 'BANK_UNAVAILABLE', 'account:']) {
      expect(shown).not.toContain(internal)
    }

    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('false')
  })

  it('hidesStepsWhenTheAnswerRanNoActions', () => {
    const wrapper = mount(AgentMessage, {
      props: {
        retryAllowed: true,
        message: message({ steps: [step({ type: 'FINAL_ANSWER', tool: null, summary: 'Ответ' })] }),
      },
    })

    expect(wrapper.find('[data-test="steps"]').exists()).toBe(false)
  })

  it('formatsAmountsInTheAnswerTextOnly', () => {
    const wrapper = mount(AgentMessage, {
      props: {
        retryAllowed: true,
        message: message({ text: 'Платёж 10000.00 BYN получателю с УНП 190000001 от 20.05.2026.' }),
      },
    })

    const text = wrapper.get('[data-test="agent-text"]')
    expect(text.get('[data-test="money"]').text()).toBe('10 000,00 BYN')
    expect(text.text()).toContain('УНП 190000001 от 20.05.2026.')
  })

  it('offersRetryForRetryableFailedTurnOnlyWhenAllowed', async () => {
    const failed = message({
      status: 'FAILED',
      text: '',
      error: { code: 'LLM_UNAVAILABLE', message: 'Модель не ответила. Повторите запрос.', retryable: true },
    })
    const wrapper = mount(AgentMessage, { props: { retryAllowed: true, message: failed } })

    const notice = wrapper.get('[data-test="agent-failure"]')
    expect(notice.text()).toContain('Модель не ответила. Повторите запрос.')
    expect(notice.text()).not.toContain('LLM_UNAVAILABLE')
    await notice.get('button').trigger('click')
    expect(wrapper.emitted('retry')).toHaveLength(1)

    await wrapper.setProps({ retryAllowed: false })
    expect(wrapper.get('[data-test="agent-failure"]').find('button').exists()).toBe(false)
  })

  it('showsClarificationWithMissingData', () => {
    const wrapper = mount(AgentMessage, {
      props: {
        retryAllowed: true,
        message: message({
          status: 'NEEDS_CLARIFICATION',
          text: 'Уточните получателя.',
          missing: ['получатель'],
          clarificationReason: 'Найдено два похожих контрагента',
        }),
      },
    })

    const clarification = wrapper.get('[data-test="clarification"]').text()
    expect(clarification).toContain('получатель')
    expect(clarification).toContain('Найдено два похожих контрагента')
  })
})
