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

  it('listsStepsWithCallResultDurationAndError', () => {
    const wrapper = mount(AgentMessage, {
      props: {
        retryAllowed: true,
        message: message({
          steps: [
            step({ arguments: { account: 'BY20ALFA30132000000000000001' }, sources: [BALANCE_SOURCE] }),
            step({
              stepId: 'step-2',
              number: 2,
              tool: 'find_payments',
              summary: null,
              status: 'FAILED',
              durationMs: 2350,
              error: { code: 'BANK_UNAVAILABLE', message: 'Банк не ответил.', retryable: true, details: {} },
            }),
          ],
        }),
      },
    })

    const steps = wrapper.get('[data-test="steps"]')
    expect(steps.element.tagName).toBe('DETAILS')
    expect(steps.text()).toContain(ru.steps.title(2))
    const [first, second] = steps.findAll('[data-test="step"]')
    expect(first?.text()).toContain('get_balances')
    expect(first?.text()).toContain('BY20ALFA30132000000000000001')
    expect(first?.get('[data-test="step-summary"]').text()).toBe('Получены остатки по 2 счетам')
    expect(spaced(first?.get('[data-test="step-duration"]').text())).toBe(`120 ${ru.units.milliseconds}`)
    expect(first?.get('[data-test="step-status"]').text()).toBe(ru.steps.status.SUCCEEDED)
    expect(second?.get('[data-test="step-status"]').text()).toBe(ru.steps.status.FAILED)
    expect(spaced(second?.get('[data-test="step-duration"]').text())).toBe(`2,4 ${ru.units.seconds}`)
    expect(second?.get('[data-test="step-error"]').text()).toContain('Банк не ответил.')
    expect(second?.text()).not.toContain('BANK_UNAVAILABLE')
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
