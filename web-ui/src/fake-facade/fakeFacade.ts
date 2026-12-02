import type {
  AuditEvent,
  AuditEventType,
  Chat,
  ChatMessage,
  ChatList,
  DemoClientList,
  EvalRun,
  EvalRunList,
  MessageChannel,
  MessageExchange,
  MessagePage,
  ModelProfileList,
  AuditEventPage,
  Overview,
  Payment,
  PaymentIntent,
  PaymentIntentCloseReason,
  PaymentIntentState,
  PaymentIntentStatus,
  Problem,
  Session,
} from '@/shared/api/types'

import {
  ALFA,
  BALANCES,
  DEMO_CLIENTS,
  FAKE_USER_ID,
  initialPayments,
  LAST_ALFA_PAYMENT,
  LOW_BALANCE_CLIENT_ID,
  MODEL_PROFILES,
  payment,
  TOTALS,
} from './fakeBank'
import {
  ALFA_DIRECTORY_SOURCE,
  ALFA_DOCUMENT_SOURCE,
  balanceReply,
  capabilitiesReply,
  clarificationReply,
  EVAL_SCENARIOS,
  evalResult,
  EVENT_TEXT,
  findPaymentReply,
  forecastReply,
  modelUnavailableReply,
  noPayerAccountReply,
  paymentDraftReply,
  reasoningReply,
  source,
  step,
} from './fakeReplies'

/** The code the bank mock accepts for `OTP_SMS`. */
export const FAKE_OTP_CODE = '123456'

const INTENT_LIFETIME_MS = 5 * 60 * 1000
/** A request with the word "срочно" gets a short deadline, to see the expiry without waiting. */
const SHORT_INTENT_LIFETIME_MS = 20 * 1000
const OTP_ATTEMPTS = 3
const DEFAULT_PAGE_SIZE = 30
const AUDIT_PAGE_SIZE = 50
const SESSION_LIFETIME_MS = 8 * 60 * 60 * 1000
const SEEDED_EXCHANGES = 40
const CHAT_TITLE_LENGTH = 60
const FIRST_DRAFT_DOCUMENT_ID = 20096000
const DEFAULT_PROFILE_ID = 'default'

export class FakeProblem extends Error {
  readonly problem: Problem

  constructor(status: number, code: string, detail: string, extensions: Partial<Problem> = {}) {
    super(detail)
    this.problem = {
      type: 'about:blank',
      title: code,
      status,
      detail,
      code,
      retryable: false,
      traceId: null,
      ...extensions,
    }
  }
}

/** Thrown to imitate nginx answering instead of the facade. */
export class FakeGatewayFailure extends Error {}

type OneTimeFailure = 'gateway' | 'agent'

interface ChatRecord {
  chat: Chat
  clientId: number
  messages: ChatMessage[]
  activeIntentId: string | null
  failuresShown: Set<OneTimeFailure>
}

/** In-memory imitation of chat-facade for development without a backend. */
export class FakeFacade {
  private readonly chats = new Map<string, ChatRecord>()
  private readonly intents = new Map<string, PaymentIntent>()
  private readonly reportedIntents = new Set<string>()
  private readonly audit: AuditEvent[] = []
  private readonly evalRuns: EvalRun[] = []
  private readonly payments = new Map<number, Payment[]>()
  private sequence = 0

  constructor() {
    for (const client of DEMO_CLIENTS) {
      this.payments.set(client.clientId, client.accountCount === 0 ? [] : initialPayments())
    }
    const firstClient = DEMO_CLIENTS[0]
    if (firstClient !== undefined) {
      this.seedLongChat(firstClient.clientId)
    }
  }

  listClients(): DemoClientList {
    return { items: DEMO_CLIENTS }
  }

  createSession(clientId: number): Session {
    const client = DEMO_CLIENTS.find((candidate) => candidate.clientId === clientId)
    if (client === undefined) {
      throw new FakeProblem(404, 'CLIENT_NOT_FOUND', 'Такого клиента нет среди демо-клиентов.')
    }
    return {
      token: `fake-${clientId}`,
      clientId,
      userId: FAKE_USER_ID,
      clientName: client.name,
      expiresAt: new Date(Date.now() + SESSION_LIFETIME_MS).toISOString(),
    }
  }

  listChats(clientId: number): ChatList {
    const items = [...this.chats.values()]
      .filter((record) => record.clientId === clientId)
      .map((record) => record.chat)
      .sort((left, right) => right.updatedAt.localeCompare(left.updatedAt))
    return { items }
  }

  createChat(clientId: number, title: string | null): Chat {
    const now = new Date().toISOString()
    const chat: Chat = { chatId: this.id('chat'), title: title ?? '', createdAt: now, updatedAt: now }
    this.chats.set(chat.chatId, {
      chat,
      clientId,
      messages: [],
      activeIntentId: null,
      failuresShown: new Set(),
    })
    return chat
  }

  listMessages(
    clientId: number,
    chatId: string,
    before: string | null,
    limit: number | null,
  ): MessagePage {
    const record = this.chatOf(clientId, chatId)
    const end = before === null ? record.messages.length : Number(before)
    const start = Math.max(0, end - (limit ?? DEFAULT_PAGE_SIZE))
    return { items: record.messages.slice(start, end), nextBefore: start > 0 ? String(start) : null }
  }

  sendMessage(
    clientId: number,
    chatId: string,
    text: string,
    channel: MessageChannel,
    modelProfile: string | null,
  ): MessageExchange {
    const record = this.chatOf(clientId, chatId)
    const normalized = text.toLowerCase()
    if (normalized.includes('сбой сети') && this.failsFirstTime(record, 'gateway')) {
      throw new FakeGatewayFailure()
    }
    const eventMessages = this.reportClosedIntent(record)
    const userMessage = this.addMessage(record, { role: 'USER', channel, text, status: null })
    this.recordEvent('USER_MESSAGE', 'chat-facade', record, {
      messageId: userMessage.messageId,
      text,
      channel,
    })
    if (record.chat.title === '') {
      record.chat.title = text.slice(0, CHAT_TITLE_LENGTH)
    }
    const agentMessage = this.addMessage(record, {
      modelProfile: modelProfile ?? DEFAULT_PROFILE_ID,
      turnId: this.id('turn'),
      ...this.reply(record, normalized),
    })
    this.recordTurn(record, agentMessage)
    return { eventMessages, userMessage, agentMessage }
  }

  getIntent(clientId: number, intentId: string): PaymentIntentState {
    const intent = this.intentOf(clientId, intentId)
    this.expireIfOverdue(intent)
    return { intent: { ...intent }, eventMessages: this.reportIntent(intent) }
  }

  confirmIntent(
    clientId: number,
    intentId: string,
    otp: string,
    requisitesHash: string,
  ): PaymentIntentState {
    const intent = this.intentOf(clientId, intentId)
    this.expireIfOverdue(intent)
    if (intent.status === 'CONFIRMED') {
      return { intent: { ...intent }, eventMessages: [] }
    }
    this.requireAwaiting(intent)
    if (requisitesHash !== intent.requisitesHash) {
      throw new FakeProblem(
        409,
        'REQUISITES_MISMATCH',
        'Реквизиты платежа изменились. Закройте окно и проверьте карточку платежа ещё раз.',
      )
    }
    if (otp !== FAKE_OTP_CODE) {
      this.rejectOtp(intent)
    }
    intent.status = 'CONFIRMED'
    intent.documentStatus = 'ACCEPTED'
    intent.bankReference = `IFT00000${intent.documentId}`
    intent.closedAt = new Date().toISOString()
    this.acceptPayment(intent)
    return { intent: { ...intent }, eventMessages: this.reportIntent(intent) }
  }

  cancelIntent(clientId: number, intentId: string): PaymentIntentState {
    const intent = this.intentOf(clientId, intentId)
    this.expireIfOverdue(intent)
    this.requireAwaiting(intent)
    this.close(intent, 'CANCELLED', 'USER_CANCELLED')
    return { intent: { ...intent }, eventMessages: this.reportIntent(intent) }
  }

  overview(clientId: number): Overview {
    const total = TOTALS[clientId]
    return {
      balances: BALANCES[clientId] ?? [],
      unavailableAccounts: [],
      totals: total === undefined ? [] : [{ currency: 'BYN', amount: total }],
      recentPayments: [...(this.payments.get(clientId) ?? [])],
      unavailableSections: [],
    }
  }

  listAudit(clientId: number, query: URLSearchParams): AuditEventPage {
    const type = query.get('type')
    const chatId = query.get('chatId')
    const from = query.get('from')
    const to = query.get('to')
    const matching = this.audit
      .filter((event) => event.clientId === clientId)
      .filter((event) => type === null || event.type === type)
      .filter((event) => chatId === null || event.chatId === chatId)
      .filter((event) => from === null || event.occurredAt >= from)
      .filter((event) => to === null || event.occurredAt < to)
      .reverse()
    const start = Number(query.get('cursor') ?? 0)
    const end = start + Number(query.get('limit') ?? AUDIT_PAGE_SIZE)
    return {
      items: matching.slice(start, end),
      nextCursor: end < matching.length ? String(end) : null,
    }
  }

  listModels(): ModelProfileList {
    return { items: MODEL_PROFILES, defaultProfile: DEFAULT_PROFILE_ID }
  }

  listEvalRuns(): EvalRunList {
    return {
      items: this.evalRuns.map((run) => ({
        ...run,
        results: run.results.map((result) => ({ ...result, scenarios: [] })),
      })),
    }
  }

  startEvalRun(profiles: string[]): EvalRun {
    const unknown = profiles.find((id) => !MODEL_PROFILES.some((profile) => profile.id === id))
    if (unknown !== undefined) {
      throw new FakeProblem(404, 'MODEL_PROFILE_NOT_FOUND', `Профиль модели «${unknown}» не найден.`)
    }
    const run: EvalRun = {
      runId: this.id('eval'),
      status: 'QUEUED',
      profiles,
      scenarioCount: EVAL_SCENARIOS.length,
      startedAt: new Date().toISOString(),
      finishedAt: null,
      results: [],
      failureReason: null,
    }
    this.evalRuns.unshift(run)
    return { ...run }
  }

  /** Every read moves the run one stage forward, so polling shows all the statuses. */
  getEvalRun(runId: string): EvalRun {
    const run = this.evalRuns.find((candidate) => candidate.runId === runId)
    if (run === undefined) {
      throw new FakeProblem(404, 'EVAL_RUN_NOT_FOUND', 'Такого прогона сравнения нет.')
    }
    if (run.status === 'QUEUED') {
      run.status = 'RUNNING'
    } else if (run.status === 'RUNNING') {
      run.status = 'COMPLETED'
      run.finishedAt = new Date().toISOString()
      run.results = run.profiles.map(evalResult)
    }
    return { ...run }
  }

  private reply(record: ChatRecord, text: string): Partial<ChatMessage> {
    if (text.includes('ошибк') && this.failsFirstTime(record, 'agent')) {
      return modelUnavailableReply()
    }
    const active = this.activeIntent(record)
    if (active !== null && /^(да|подтверждаю|отправляй)/.test(text)) {
      return {
        text: 'Чтобы отправить платёж, введите код из СМС в окне подтверждения.',
        steps: [step(1, 'request_otp_dialog', {}, 'Окно подтверждения запрошено')],
        actions: [{ type: 'OPEN_OTP_DIALOG', paymentIntent: { ...active } }],
      }
    }
    if (active !== null && /^(нет|отмен)/.test(text)) {
      this.close(active, 'CANCELLED', 'USER_CANCELLED')
      this.reportedIntents.add(active.intentId)
      return {
        text: 'Платёж отменён: черновик в банке не подписан и исполнен не будет.',
        steps: [step(1, 'cancel_payment', { intentId: active.intentId }, 'Намерение отменено')],
      }
    }
    return this.replyByTopic(record, text)
  }

  private replyByTopic(record: ChatRecord, text: string): Partial<ChatMessage> {
    const total = TOTALS[record.clientId] ?? '0.00'
    if (text.includes('почему')) {
      return reasoningReply([...record.messages].reverse().find((item) => item.role === 'AGENT'))
    }
    if (/(повтори|оплати|заплати|переведи)/.test(text)) {
      return text.includes('альф') ? this.preparePayment(record, text) : clarificationReply()
    }
    if (/(хватит|прогноз)/.test(text)) {
      return forecastReply(total)
    }
    if (/(платил|платеж|платёж|найди)/.test(text)) {
      return findPaymentReply(text.includes('альф'))
    }
    if (/(счет|счёт|баланс|остат|денег)/.test(text)) {
      return balanceReply(record.clientId, BALANCES[record.clientId] ?? [], total)
    }
    return capabilitiesReply()
  }

  private preparePayment(record: ChatRecord, text: string): Partial<ChatMessage> {
    const payer = BALANCES[record.clientId]?.[0]
    if (payer === undefined) {
      return noPayerAccountReply()
    }
    const previous = this.activeIntent(record)
    if (previous !== null) {
      this.close(previous, 'CANCELLED', 'SUPERSEDED')
    }
    const lifetimeMs = text.includes('срочно') ? SHORT_INTENT_LIFETIME_MS : INTENT_LIFETIME_MS
    const intent = this.createIntent(record, payer.account, payer.balance, lifetimeMs)
    return {
      ...paymentDraftReply(),
      actions: [{ type: 'SHOW_PAYMENT_CONFIRMATION', paymentIntent: { ...intent } }],
    }
  }

  private createIntent(
    record: ChatRecord,
    payerAccount: string,
    available: string,
    lifetimeMs: number,
  ): PaymentIntent {
    const now = Date.now()
    const intentId = this.id('intent')
    const intent: PaymentIntent = {
      intentId,
      clientId: record.clientId,
      chatId: record.chat.chatId,
      status: 'AWAITING_CONFIRMATION',
      closeReason: null,
      requisites: {
        amount: LAST_ALFA_PAYMENT.amount,
        currency: 'BYN',
        purpose: LAST_ALFA_PAYMENT.purpose,
        payerAccount,
        recipient: ALFA,
      },
      requisitesHash: `fake-hash-${intentId}`,
      requisiteSources: [
        { field: 'RECIPIENT_NAME', source: ALFA_DIRECTORY_SOURCE },
        { field: 'RECIPIENT_UNP', source: ALFA_DIRECTORY_SOURCE },
        { field: 'RECIPIENT_ACCOUNT', source: ALFA_DIRECTORY_SOURCE },
        { field: 'RECIPIENT_BANK_NAME', source: ALFA_DIRECTORY_SOURCE },
        { field: 'RECIPIENT_BANK_BIC', source: ALFA_DIRECTORY_SOURCE },
        { field: 'AMOUNT', source: ALFA_DOCUMENT_SOURCE },
        { field: 'PURPOSE', source: ALFA_DOCUMENT_SOURCE },
        { field: 'PAYER_ACCOUNT', source: source('CLIENT_PROFILE', String(record.clientId)) },
      ],
      warnings:
        record.clientId === LOW_BALANCE_CLIENT_ID
          ? [
              {
                code: 'INSUFFICIENT_FUNDS',
                message: 'На счёте списания недостаточно средств.',
                available,
                required: LAST_ALFA_PAYMENT.amount,
                shortfall: LAST_ALFA_PAYMENT.shortfallForLowBalance,
              },
            ]
          : [],
      documentId: FIRST_DRAFT_DOCUMENT_ID + this.sequence,
      documentStatus: 'DRAFT',
      bankReference: null,
      otpAttemptsLeft: OTP_ATTEMPTS,
      createdAt: new Date(now).toISOString(),
      expiresAt: new Date(now + lifetimeMs).toISOString(),
      closedAt: null,
    }
    this.intents.set(intentId, intent)
    record.activeIntentId = intentId
    this.recordPaymentEvent('PAYMENT_DRAFT_PREPARED', intent)
    this.recordPaymentEvent('CONFIRMATION_REQUESTED', intent)
    return intent
  }

  private activeIntent(record: ChatRecord): PaymentIntent | null {
    const intent =
      record.activeIntentId === null ? undefined : this.intents.get(record.activeIntentId)
    if (intent === undefined) {
      return null
    }
    this.expireIfOverdue(intent)
    return intent.status === 'AWAITING_CONFIRMATION' ? intent : null
  }

  private expireIfOverdue(intent: PaymentIntent): void {
    if (intent.status === 'AWAITING_CONFIRMATION' && Date.parse(intent.expiresAt) <= Date.now()) {
      this.close(intent, 'EXPIRED', 'CONFIRMATION_TIMEOUT')
    }
  }

  private requireAwaiting(intent: PaymentIntent): void {
    if (intent.status === 'EXPIRED') {
      throw new FakeProblem(
        409,
        'INTENT_EXPIRED',
        'Срок подтверждения истёк. Попросите ассистента подготовить платёж заново.',
      )
    }
    if (intent.status !== 'AWAITING_CONFIRMATION') {
      throw new FakeProblem(
        409,
        'INTENT_ALREADY_FINAL',
        'Этот платёж уже завершён и не может быть изменён.',
      )
    }
  }

  private rejectOtp(intent: PaymentIntent): never {
    intent.otpAttemptsLeft -= 1
    if (intent.otpAttemptsLeft === 0) {
      this.close(intent, 'FAILED', 'OTP_ATTEMPTS_EXHAUSTED')
    }
    throw new FakeProblem(422, 'OTP_INVALID', 'Неверный код подтверждения.', {
      attemptsLeft: intent.otpAttemptsLeft,
    })
  }

  private close(
    intent: PaymentIntent,
    status: PaymentIntentStatus,
    reason: PaymentIntentCloseReason,
  ): void {
    intent.status = status
    intent.closeReason = reason
    intent.closedAt = new Date().toISOString()
    this.recordPaymentEvent(
      status === 'EXPIRED' ? 'CONFIRMATION_EXPIRED' : status === 'FAILED' ? 'ERROR' : 'PAYMENT_CANCELLED',
      intent,
    )
  }

  private acceptPayment(intent: PaymentIntent): void {
    this.recordPaymentEvent('PAYMENT_CONFIRMED', intent)
    this.payments.get(intent.clientId)?.unshift(
      payment({
        documentId: intent.documentId,
        status: 'ACCEPTED',
        statusDescription: 'Принят банком',
        documentDate: new Date().toISOString().slice(0, 'YYYY-MM-DD'.length),
        amount: intent.requisites.amount,
        currency: intent.requisites.currency,
        purpose: intent.requisites.purpose,
        recipientName: intent.requisites.recipient.name,
        recipientUnp: intent.requisites.recipient.unp,
        recipientAccount: intent.requisites.recipient.account,
        reference: intent.bankReference,
      }),
    )
  }

  private reportClosedIntent(record: ChatRecord): ChatMessage[] {
    const intent =
      record.activeIntentId === null ? undefined : this.intents.get(record.activeIntentId)
    if (intent === undefined) {
      return []
    }
    this.expireIfOverdue(intent)
    return this.reportIntent(intent)
  }

  /** One intent - one event message, as the real facade does. */
  private reportIntent(intent: PaymentIntent): ChatMessage[] {
    const record = this.chats.get(intent.chatId)
    if (
      record === undefined ||
      intent.status === 'AWAITING_CONFIRMATION' ||
      this.reportedIntents.has(intent.intentId)
    ) {
      return []
    }
    this.reportedIntents.add(intent.intentId)
    const text = EVENT_TEXT[intent.status]
    return [
      this.addMessage(record, {
        role: 'SYSTEM_EVENT',
        text,
        steps: [{ ...step(1, null, {}, text), type: 'DIALOG_EVENT' }],
      }),
    ]
  }

  private addMessage(record: ChatRecord, fields: Partial<ChatMessage>): ChatMessage {
    const message: ChatMessage = {
      messageId: this.id('msg'),
      chatId: record.chat.chatId,
      role: 'AGENT',
      channel: null,
      text: '',
      status: 'COMPLETED',
      facts: [],
      assumptions: [],
      gaps: [],
      missing: [],
      clarificationReason: null,
      steps: [],
      actions: [],
      turnId: null,
      modelProfile: null,
      error: null,
      createdAt: new Date().toISOString(),
      ...fields,
    }
    record.messages.push(message)
    record.chat.updatedAt = message.createdAt
    return message
  }

  private recordTurn(record: ChatRecord, agentMessage: ChatMessage): void {
    for (const toolStep of agentMessage.steps.filter((item) => item.type === 'TOOL_CALL')) {
      this.recordEvent('TOOL_CALL', 'agent-processor', record, {
        stepId: toolStep.stepId,
        tool: toolStep.tool,
        status: toolStep.status,
        summary: toolStep.summary,
        durationMs: toolStep.durationMs,
      })
    }
    this.recordEvent('AGENT_REPLY', 'chat-facade', record, {
      messageId: agentMessage.messageId,
      status: agentMessage.status,
      text: agentMessage.text,
      stepCount: agentMessage.steps.length,
      errorCode: agentMessage.error?.code ?? null,
    })
  }

  private recordEvent(
    type: AuditEventType,
    service: string,
    record: ChatRecord,
    payload: Record<string, unknown>,
  ): void {
    this.audit.push({
      eventId: this.id('evt'),
      occurredAt: new Date().toISOString(),
      service,
      type,
      clientId: record.clientId,
      userId: FAKE_USER_ID,
      chatId: record.chat.chatId,
      turnId: null,
      traceId: null,
      payload,
    })
  }

  private recordPaymentEvent(type: AuditEventType, intent: PaymentIntent): void {
    const record = this.chats.get(intent.chatId)
    if (record === undefined) {
      return
    }
    this.recordEvent(type, 'payment-processor', record, {
      intentId: intent.intentId,
      documentId: intent.documentId,
      amount: intent.requisites.amount,
      currency: intent.requisites.currency,
      recipientName: intent.requisites.recipient.name,
      recipientUnp: intent.requisites.recipient.unp,
      recipientAccount: intent.requisites.recipient.account,
      payerAccount: intent.requisites.payerAccount,
      purpose: intent.requisites.purpose,
      requisitesHash: intent.requisitesHash,
      status: intent.status,
      closeReason: intent.closeReason,
      bankReference: intent.bankReference,
    })
  }

  private failsFirstTime(record: ChatRecord, failure: OneTimeFailure): boolean {
    if (record.failuresShown.has(failure)) {
      return false
    }
    record.failuresShown.add(failure)
    return true
  }

  private chatOf(clientId: number, chatId: string): ChatRecord {
    const record = this.chats.get(chatId)
    if (record === undefined || record.clientId !== clientId) {
      throw new FakeProblem(404, 'NOT_FOUND', 'Чат не найден. Откройте другой чат или начните новый.')
    }
    return record
  }

  private intentOf(clientId: number, intentId: string): PaymentIntent {
    const intent = this.intents.get(intentId)
    if (intent === undefined || intent.clientId !== clientId) {
      throw new FakeProblem(
        404,
        'INTENT_NOT_FOUND',
        'Платёж не найден. Попросите ассистента подготовить его заново.',
      )
    }
    return intent
  }

  /** A long chat, so that loading older messages can be seen without typing forty requests. */
  private seedLongChat(clientId: number): void {
    const chat = this.createChat(clientId, 'Пример длинной истории')
    const record = this.chatOf(clientId, chat.chatId)
    for (let number = 1; number <= SEEDED_EXCHANGES; number += 1) {
      this.addMessage(record, {
        role: 'USER',
        channel: 'TEXT',
        status: null,
        text: `Вопрос ${number}`,
      })
      this.addMessage(record, { text: `Ответ ${number}` })
    }
  }

  private id(prefix: string): string {
    this.sequence += 1
    return `${prefix}-${this.sequence}`
  }
}
