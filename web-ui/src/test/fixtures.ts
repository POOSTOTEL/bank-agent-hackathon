import type {
  Chat,
  ChatMessage,
  MessageExchange,
  PaymentIntent,
  PaymentIntentState,
  TurnStep,
} from '@/shared/api/types'

export const NOW = Date.parse('2026-05-20T10:00:00Z')
export const CHAT_ID = 'c0a8012e-0000-4000-8000-000000000001'
export const INTENT_ID = 'b1f0c2d3-0000-4000-8000-000000000002'
export const REQUISITES_HASH = 'sha256:4f9a0c1e'
export const RECIPIENT_ACCOUNT = 'BY86ALFA30122000000000000002'
export const PAYER_ACCOUNT = 'BY20ALFA30132000000000000001'

export function chat(overrides: Partial<Chat> = {}): Chat {
  return {
    chatId: CHAT_ID,
    title: 'Новый чат',
    createdAt: '2026-05-20T09:59:00Z',
    updatedAt: '2026-05-20T09:59:00Z',
    ...overrides,
  }
}

export function paymentIntent(overrides: Partial<PaymentIntent> = {}): PaymentIntent {
  return {
    intentId: INTENT_ID,
    clientId: 2000000020,
    chatId: CHAT_ID,
    status: 'AWAITING_CONFIRMATION',
    closeReason: null,
    requisites: {
      amount: '1250.50',
      currency: 'BYN',
      purpose: 'Оплата по счёту 15 от 18.05.2026',
      payerAccount: PAYER_ACCOUNT,
      recipient: {
        name: 'ООО АСТРА',
        unp: '190000007',
        account: RECIPIENT_ACCOUNT,
        bankName: 'ЗАО Альфа-Банк',
        bankBic: 'ALFABY2X',
      },
    },
    requisitesHash: REQUISITES_HASH,
    requisiteSources: [
      {
        field: 'RECIPIENT_NAME',
        source: { type: 'COUNTERPARTY_DIRECTORY', api: 'GET /counterparties', entityId: 'CP-007', reference: null },
      },
      {
        field: 'RECIPIENT_ACCOUNT',
        source: { type: 'COUNTERPARTY_DIRECTORY', api: 'GET /counterparties', entityId: 'CP-007', reference: null },
      },
      {
        field: 'AMOUNT',
        source: { type: 'USER_REQUEST', api: null, entityId: null, reference: null },
      },
    ],
    warnings: [],
    documentId: 501,
    documentStatus: 'READY_TO_SIGN',
    bankReference: null,
    otpAttemptsLeft: 3,
    createdAt: '2026-05-20T10:00:00Z',
    expiresAt: '2026-05-20T10:10:00Z',
    closedAt: null,
    ...overrides,
  }
}

export function intentState(intent: PaymentIntent, eventMessages: ChatMessage[] = []): PaymentIntentState {
  return { intent, eventMessages }
}

export function step(overrides: Partial<TurnStep> = {}): TurnStep {
  return {
    stepId: 'step-1',
    number: 1,
    type: 'TOOL_CALL',
    tool: 'get_balances',
    arguments: {},
    summary: 'Получены остатки по 2 счетам',
    sources: [],
    status: 'SUCCEEDED',
    error: null,
    durationMs: 120,
    ...overrides,
  }
}

export function message(overrides: Partial<ChatMessage> = {}): ChatMessage {
  return {
    messageId: 'm-agent-1',
    chatId: CHAT_ID,
    role: 'AGENT',
    channel: null,
    text: 'Готово.',
    status: 'COMPLETED',
    facts: [],
    assumptions: [],
    gaps: [],
    missing: [],
    clarificationReason: null,
    steps: [],
    actions: [],
    turnId: 't-1',
    modelProfile: null,
    error: null,
    createdAt: '2026-05-20T10:00:00Z',
    ...overrides,
  }
}

export function userMessage(text: string, messageId = 'm-user-1'): ChatMessage {
  return message({ messageId, role: 'USER', channel: 'TEXT', text, status: null, turnId: null })
}

export function exchange(
  userText: string,
  agent: Partial<ChatMessage> = {},
  suffix = '1',
): MessageExchange {
  return {
    eventMessages: [],
    userMessage: userMessage(userText, `m-user-${suffix}`),
    agentMessage: message({ messageId: `m-agent-${suffix}`, ...agent }),
  }
}
