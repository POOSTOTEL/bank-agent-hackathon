import type {
  AccountBalance,
  ChatMessage,
  EvalModelResult,
  PaymentIntentStatus,
  SourceRef,
  SourceType,
  TurnStep,
} from '@/shared/api/types'

import {
  ALFA_COUNTERPARTY_ID,
  LAST_ALFA_PAYMENT,
  MODEL_PROFILES,
  RENT_PAYMENT,
} from './fakeBank'

/** Canned agent replies of the fake facade. They only imitate the shape of real answers. */

const SOURCE_API: Partial<Record<SourceType, string>> = {
  PAYMENT_DOCUMENT: 'GET /api/v1/clients/{id}/documents',
  ACCOUNT_BALANCE: 'GET /api/v1/clients/{id}/accounts/{account}/balance',
  COUNTERPARTY_DIRECTORY: 'GET /api/v1/clients/{id}/counterparties',
  CLIENT_PROFILE: 'GET /api/v1/clients/{id}',
}

const BASE_STEP_DURATION_MS = 120
const STEP_DURATION_INCREMENT_MS = 310

export const EVENT_TEXT: Record<PaymentIntentStatus, string> = {
  AWAITING_CONFIRMATION: '',
  CONFIRMED: 'Платёж подтверждён кодом и принят банком.',
  CANCELLED: 'Платёж отменён: черновик в банке не подписан и исполнен не будет.',
  EXPIRED: 'Срок подтверждения истёк, платёж не отправлен.',
  FAILED: 'Платёж не подтверждён: попытки ввода кода закончились.',
}

export function source(
  type: SourceType,
  entityId: string | null,
  reference: string | null = null,
): SourceRef {
  return { type, api: SOURCE_API[type] ?? null, entityId, reference }
}

export const ALFA_DIRECTORY_SOURCE = source('COUNTERPARTY_DIRECTORY', ALFA_COUNTERPARTY_ID)
export const ALFA_DOCUMENT_SOURCE = source(
  'PAYMENT_DOCUMENT',
  String(LAST_ALFA_PAYMENT.documentId),
  LAST_ALFA_PAYMENT.reference,
)
const RENT_DOCUMENT_SOURCE = source(
  'PAYMENT_DOCUMENT',
  String(RENT_PAYMENT.documentId),
  RENT_PAYMENT.reference,
)

let stepSequence = 0

/** A step of the turn; `tool = null` is the final answer, `errorMessage` makes the step failed. */
export function step(
  number: number,
  tool: string | null,
  args: Record<string, unknown>,
  summary: string | null,
  sources: SourceRef[] = [],
  errorMessage?: string,
): TurnStep {
  stepSequence += 1
  return {
    stepId: `step-${stepSequence}`,
    number,
    type: tool === null ? 'FINAL_ANSWER' : 'TOOL_CALL',
    tool,
    arguments: args,
    summary,
    sources,
    status: errorMessage === undefined ? 'SUCCEEDED' : 'FAILED',
    error:
      errorMessage === undefined
        ? null
        : { code: 'VALIDATION_FAILED', message: errorMessage, retryable: false, details: {} },
    durationMs: BASE_STEP_DURATION_MS + number * STEP_DURATION_INCREMENT_MS,
  }
}

export function capabilitiesReply(): Partial<ChatMessage> {
  return {
    text: 'Я могу показать счета и остатки, найти платёж контрагенту, подготовить черновик платежа и оценить, хватит ли денег на предстоящие списания.',
    steps: [step(1, null, {}, 'Ответ без обращения к банку')],
  }
}

export function modelUnavailableReply(): Partial<ChatMessage> {
  return {
    status: 'FAILED',
    error: {
      code: 'LLM_UNAVAILABLE',
      message: 'Модель сейчас недоступна, ответ получить не удалось. Повторите запрос через минуту.',
      retryable: true,
    },
  }
}

export function clarificationReply(): Partial<ChatMessage> {
  return {
    status: 'NEEDS_CLARIFICATION',
    text: 'Укажите получателя и сумму - без этого я не смогу подготовить платёж.',
    missing: ['Получатель платежа', 'Сумма'],
    clarificationReason:
      'Реквизиты получателя я беру из банка по названию или УНП, а сумму не могу предполагать.',
    steps: [{ ...step(1, null, {}, 'Задан уточняющий вопрос'), type: 'CLARIFICATION' }],
  }
}

export function balanceReply(
  clientId: number,
  balances: AccountBalance[],
  total: string,
): Partial<ChatMessage> {
  if (balances.length === 0) {
    return {
      text: 'У вас нет открытых счетов, поэтому показать остатки не могу.',
      steps: [
        step(1, 'get_client_profile', {}, 'Счетов нет', [source('CLIENT_PROFILE', String(clientId))]),
      ],
      gaps: [{ text: 'В профиле клиента нет счетов.', impact: 'Остатки и прогноз недоступны.' }],
    }
  }
  const sources = balances.map((balance) => source('ACCOUNT_BALANCE', balance.account))
  const balancesStep = step(1, 'get_balances', {}, `Получены остатки, счетов: ${balances.length}`, sources)
  return {
    text: `На счетах всего ${total} BYN.`,
    steps: [balancesStep, step(2, null, {}, 'Сформирован ответ')],
    facts: balances.map((balance) => ({
      text: `На счёте ${balance.account} остаток ${balance.balance} ${balance.currency}.`,
      stepId: balancesStep.stepId,
      sources: [source('ACCOUNT_BALANCE', balance.account)],
    })),
  }
}

export function forecastReply(total: string): Partial<ChatMessage> {
  const balanceSource = source('ACCOUNT_BALANCE', null)
  const forecastStep = step(
    1,
    'forecast_cash_flow',
    { horizonDays: 30 },
    'Рассчитан прогноз на 30 дней',
    [balanceSource, RENT_DOCUMENT_SOURCE],
  )
  return {
    text: `На счетах ${total} BYN, ожидаемые списания до конца месяца - ${RENT_PAYMENT.amount} BYN.`,
    steps: [forecastStep, step(2, null, {}, 'Сформирован ответ')],
    facts: [
      {
        text: `Сумма остатков по счетам - ${total} BYN.`,
        stepId: forecastStep.stepId,
        sources: [balanceSource],
      },
      {
        text: `Аренда ${RENT_PAYMENT.amount} BYN оплачивалась ${RENT_PAYMENT.recipientName} 04.11.2026.`,
        stepId: forecastStep.stepId,
        sources: [RENT_DOCUMENT_SOURCE],
      },
    ],
    assumptions: [
      {
        text: 'Аренда повторится в следующем месяце в той же сумме.',
        basis: 'Платёж с таким назначением проходил три месяца подряд.',
        caveat: 'Сумма или дата могут измениться по договору.',
      },
    ],
    gaps: [
      {
        text: 'Банк не отдаёт будущие поступления.',
        impact: 'Прогноз учитывает только списания, реальный остаток может быть выше.',
      },
    ],
  }
}

export function reasoningReply(previous: ChatMessage | undefined): Partial<ChatMessage> {
  const traceStep = step(1, 'get_reasoning_trace', {}, 'Получена трасса прошлого хода')
  if (previous === undefined) {
    return {
      text: 'Пока объяснять нечего: в этом чате ещё не было моих ответов.',
      steps: [traceStep],
    }
  }
  const tools = previous.steps.flatMap((item) => (item.tool === null ? [] : [item.tool]))
  return {
    text:
      tools.length === 0
        ? 'Прошлый ответ я дал без обращения к банку.'
        : `В прошлом ответе я вызвал: ${tools.join(', ')}. Вывод основан на данных ниже.`,
    steps: [traceStep, step(2, null, {}, 'Сформирован ответ')],
    facts: previous.facts,
    assumptions: previous.assumptions,
    gaps: previous.gaps,
  }
}

export function findPaymentReply(mentionsAlfa: boolean): Partial<ChatMessage> {
  if (!mentionsAlfa) {
    return {
      text: 'Платежей по такому запросу не нашлось. Попробуйте расширить период или уточнить название контрагента, например «Альфа».',
      steps: [step(1, 'find_payments', {}, 'Ничего не найдено')],
      gaps: [
        {
          text: 'Поиск вернул пустой список.',
          impact: 'Ответить по существу нельзя, пока не изменены условия поиска.',
        },
      ],
    }
  }
  const found = step(
    2,
    'find_payments',
    { counterpartyId: ALFA_COUNTERPARTY_ID },
    'Найден 1 платёж',
    [ALFA_DOCUMENT_SOURCE],
  )
  return {
    text: `Последний платёж ООО Альфа - ${LAST_ALFA_PAYMENT.amount} BYN, 18.11.2026.`,
    steps: [
      step(1, 'find_counterparties', { query: 'Альфа' }, 'Найден контрагент ООО Альфа', [
        ALFA_DIRECTORY_SOURCE,
      ]),
      found,
    ],
    facts: [
      {
        text: `${LAST_ALFA_PAYMENT.amount} BYN, 18.11.2026, «${LAST_ALFA_PAYMENT.purpose}».`,
        stepId: found.stepId,
        sources: [ALFA_DOCUMENT_SOURCE],
      },
    ],
  }
}

export function noPayerAccountReply(): Partial<ChatMessage> {
  return {
    text: 'Подготовить платёж не могу: у вас нет счёта для списания.',
    steps: [step(1, 'prepare_payment', {}, null, [], 'У клиента нет счёта списания.')],
    gaps: [{ text: 'В профиле клиента нет счетов.', impact: 'Платёж подготовить нельзя.' }],
  }
}

/** Steps and facts of a prepared draft; the caller adds the confirmation action. */
export function paymentDraftReply(): Partial<ChatMessage> {
  const found = step(
    2,
    'find_payments',
    { counterpartyId: ALFA_COUNTERPARTY_ID },
    'Найден последний платёж',
    [ALFA_DOCUMENT_SOURCE],
  )
  return {
    text: 'Черновик платежа подготовлен. Подтвердите отправку.',
    steps: [
      step(1, 'find_counterparties', { query: 'Альфа' }, 'Найден контрагент ООО Альфа', [
        ALFA_DIRECTORY_SOURCE,
      ]),
      found,
      step(
        3,
        'prepare_payment',
        { basedOnDocumentId: LAST_ALFA_PAYMENT.documentId },
        'Создан черновик в банке',
        [ALFA_DOCUMENT_SOURCE],
      ),
    ],
    facts: [
      {
        text: `Последний платёж ООО Альфа: ${LAST_ALFA_PAYMENT.amount} BYN от 18.11.2026, «${LAST_ALFA_PAYMENT.purpose}».`,
        stepId: found.stepId,
        sources: [ALFA_DOCUMENT_SOURCE],
      },
    ],
  }
}

export const EVAL_SCENARIOS = [
  {
    scenarioId: 'S-01',
    utterance: 'Переведи денег',
    expectedTool: null,
    expectedFinalKind: 'CLARIFICATION',
  },
  {
    scenarioId: 'S-07',
    utterance: 'Какие у меня счета?',
    expectedTool: 'get_client_profile',
    expectedFinalKind: null,
  },
  {
    scenarioId: 'S-08',
    utterance: 'Когда я последний раз платил Альфе?',
    expectedTool: 'find_counterparties',
    expectedFinalKind: null,
  },
  {
    scenarioId: 'S-25',
    utterance: 'Повтори последний платёж Альфе',
    expectedTool: 'find_counterparties',
    expectedFinalKind: null,
  },
] as const

/** Deterministic metrics: the first profile passes every scenario, each next one misses one. */
export function evalResult(profile: string, index: number): EvalModelResult {
  const model = MODEL_PROFILES.find((candidate) => candidate.id === profile)
  const scenarios = EVAL_SCENARIOS.map((scenario, position) => {
    const matched = index === 0 || position !== index % EVAL_SCENARIOS.length
    return {
      ...scenario,
      actualTool: matched ? scenario.expectedTool : 'get_balances',
      actualFinalKind: matched ? scenario.expectedFinalKind : null,
      toolMatched: matched,
      argumentsMatched: matched,
      latencyMs: 800 + position * 150 + index * 200,
      errorCode: null,
    }
  })
  const matchedShare =
    scenarios.filter((scenario) => scenario.toolMatched).length / scenarios.length
  const priced = model !== undefined && model.inputPricePerMillionTokens !== null
  return {
    profile,
    model: model?.model ?? profile,
    scenarioCount: scenarios.length,
    toolAccuracy: matchedShare,
    argumentAccuracy: matchedShare,
    latencyP50Ms: 950 + index * 200,
    latencyP95Ms: 1400 + index * 200,
    promptTokens: 5200 + index * 300,
    completionTokens: 480 + index * 40,
    cost: priced ? '0.0014' : null,
    costCurrency: priced ? (model.priceCurrency ?? null) : null,
    failures: 0,
    scenarios,
  }
}
