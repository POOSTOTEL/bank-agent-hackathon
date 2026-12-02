import { describe, expect, it } from 'vitest'

import { ru } from '@/shared/i18n/ru'
import { step } from '@/test/fixtures'

import { assistantSteps } from './assistantSteps'

describe('assistantSteps', () => {
  it('keepsOnlyExecutedToolCallsInTheOrderTheyRan', () => {
    const steps = assistantSteps([
      step({ stepId: 's-3', number: 3, tool: 'prepare_payment', summary: 'Подготовлен черновик платежа' }),
      step({ stepId: 's-0', number: 0, type: 'TEXT_NORMALIZATION', tool: null, summary: 'Запрос разобран' }),
      step({ stepId: 's-1', number: 1, tool: 'find_payments', summary: 'Найдено платежей: 1, показано: 1' }),
      step({ stepId: 's-2', number: 2, tool: 'find_counterparties', summary: 'Найдено контрагентов: 1 (Альфа)' }),
      step({ stepId: 's-4', number: 4, type: 'FINAL_ANSWER', tool: null, summary: 'Ответ' }),
    ])

    expect(steps.map((item) => item.title)).toEqual([
      ru.steps.tool.find_payments.done,
      ru.steps.tool.find_counterparties.done,
      ru.steps.tool.prepare_payment.done,
    ])
    expect(steps.map((item) => item.result)).toEqual([
      'Найдено платежей: 1, показано: 1',
      'Найдено контрагентов: 1 (Альфа)',
      'Подготовлен черновик платежа',
    ])
    expect(steps.every((item) => !item.failed && !item.stopped)).toBe(true)
  })

  it('namesEveryKnownToolInPlainRussianAndAnUnknownOneGenerically', () => {
    const tools = [
      'get_client_profile',
      'get_balances',
      'find_counterparties',
      'find_payments',
      'summarize_payments',
      'prepare_payment',
      'get_pending_payment',
      'cancel_payment',
      'request_otp_dialog',
      'forecast_cash_flow',
      'get_reasoning_trace',
    ]
    const titles = assistantSteps(tools.map((tool, index) => step({ stepId: tool, number: index + 1, tool })))
      .map((item) => item.title)

    expect(titles).toHaveLength(tools.length)
    titles.forEach((title, index) => {
      expect(title).not.toContain(tools[index])
      expect(title).not.toBe(ru.steps.fallback.done)
    })
    expect(titles[4]).toBe('Посчитал платежи')
    expect(assistantSteps([step({ tool: 'new_internal_tool' })])[0]?.title).toBe(ru.steps.fallback.done)
  })

  it('showsWhereTheAssistantStoppedAfterAFailedStep', () => {
    const steps = assistantSteps([
      step({ stepId: 's-1', number: 1, tool: 'find_payments', summary: 'Найдено платежей: 1, показано: 1' }),
      step({
        stepId: 's-2',
        number: 2,
        tool: 'prepare_payment',
        summary: null,
        status: 'FAILED',
        error: { code: 'BANK_UNAVAILABLE', message: 'Банк не ответил.', retryable: true, details: {} },
      }),
    ])

    expect(steps[1]).toMatchObject({
      title: ru.steps.tool.prepare_payment.failed,
      result: 'Банк не ответил.',
      failed: true,
      stopped: true,
    })
  })

  it('doesNotMarkAFailureTheAssistantRecoveredFrom', () => {
    const steps = assistantSteps([
      step({ stepId: 's-1', number: 1, tool: 'find_counterparties', status: 'FAILED', summary: null }),
      step({ stepId: 's-2', number: 2, tool: 'find_counterparties' }),
    ])

    expect(steps[0]).toMatchObject({ failed: true, stopped: false, result: null })
    expect(steps[0]?.title).toBe(ru.steps.tool.find_counterparties.failed)
  })

  it.each(['PAYMENT_CLARIFICATION_REQUIRED', 'PAYMENT_DETAILS_MISSING', 'PAYMENT_ALREADY_PREPARED_IN_TURN', 'NO_PENDING_PAYMENT'])(
    'showsAnExpectedRefusal%sAsAQuestionNotAFailure',
    (code) => {
      const steps = assistantSteps([
        step({
          stepId: 's-1',
          number: 1,
          tool: 'prepare_payment',
          summary: null,
          status: 'FAILED',
          error: { code, message: 'Нужно выбрать счёт списания.', retryable: false, details: {} },
        }),
      ])

      expect(steps[0]).toMatchObject({
        title: ru.steps.needsInput,
        result: 'Нужно выбрать счёт списания.',
        failed: false,
        stopped: false,
      })
    },
  )
})
