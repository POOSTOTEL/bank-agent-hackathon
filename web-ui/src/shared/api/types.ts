/** Types of the chat-facade API. Source: contracts/openapi/facade.yaml. */

/** Decimal string such as `"1250.00"`; never converted to a JavaScript number. */
export type Money = string

export interface FieldViolation {
  field: string
  message: string
}

export interface Problem {
  type: string
  title: string
  status: number
  detail: string
  instance?: string
  code: string
  retryable: boolean
  traceId?: string | null
  violations?: FieldViolation[]
  attemptsLeft?: number
}

export type ClientType = 'LEGAL_ENTITY' | 'SOLE_PROPRIETOR'

export interface DemoClient {
  clientId: number
  name: string
  unp: string
  type: ClientType | null
  accountCount: number
  /** Another session works with the client now, so it cannot be chosen. */
  busy: boolean
}

export interface DemoClientList {
  items: DemoClient[]
}

export interface CreateSessionRequest {
  clientId: number
}

export interface Session {
  token: string
  clientId: number
  userId: number
  clientName: string
  expiresAt: string
}

export interface Chat {
  chatId: string
  title: string
  createdAt: string
  updatedAt: string
}

export interface ChatList {
  items: Chat[]
}

export interface CreateChatRequest {
  title?: string | null
}

export type ConversationRole = 'USER' | 'AGENT' | 'SYSTEM_EVENT'

export type MessageChannel = 'TEXT' | 'VOICE'

export type TurnStatus = 'COMPLETED' | 'NEEDS_CLARIFICATION' | 'INCOMPLETE' | 'FAILED'

export type SourceType =
  | 'CLIENT_PROFILE'
  | 'ACCOUNT_BALANCE'
  | 'COUNTERPARTY_DIRECTORY'
  | 'PAYMENT_DOCUMENT'
  | 'USER_REQUEST'
  | 'SERVICE_DEFAULT'

export interface SourceRef {
  type: SourceType
  api: string | null
  entityId: string | null
  reference: string | null
}

export interface AnswerFact {
  text: string
  stepId: string
  sources: SourceRef[]
}

export interface Assumption {
  text: string
  basis: string | null
  caveat: string | null
}

export interface DataGap {
  text: string
  impact: string | null
}

export interface ToolError {
  code: string
  message: string
  retryable: boolean
  details: Record<string, unknown>
}

export type StepType =
  | 'TEXT_NORMALIZATION'
  | 'TOOL_CALL'
  | 'FINAL_ANSWER'
  | 'CLARIFICATION'
  | 'DIALOG_EVENT'

export type StepStatus = 'SUCCEEDED' | 'FAILED'

export interface TurnStep {
  stepId: string
  number: number
  type: StepType
  tool: string | null
  arguments: Record<string, unknown>
  summary: string | null
  sources: SourceRef[]
  status: StepStatus
  error: ToolError | null
  durationMs: number
}

/**
 * `UPDATE_PAYMENT_STATUS` carries the new state of an intent shown earlier, for example after the
 * agent cancelled it at the user's request; the UI applies it to every view of that intent.
 */
export type UiActionType = 'SHOW_PAYMENT_CONFIRMATION' | 'OPEN_OTP_DIALOG' | 'UPDATE_PAYMENT_STATUS'

export interface UiAction {
  type: UiActionType
  paymentIntent: PaymentIntent
}

export interface MessageError {
  code: string
  message: string
  retryable: boolean
}

export interface ChatMessage {
  messageId: string
  chatId: string
  role: ConversationRole
  channel: MessageChannel | null
  text: string
  status: TurnStatus | null
  facts: AnswerFact[]
  assumptions: Assumption[]
  gaps: DataGap[]
  missing: string[]
  clarificationReason: string | null
  steps: TurnStep[]
  actions: UiAction[]
  turnId: string | null
  modelProfile: string | null
  error: MessageError | null
  createdAt: string
}

export interface MessagePage {
  items: ChatMessage[]
  nextBefore: string | null
}

export interface SendMessageRequest {
  text: string
  modelProfile?: string | null
}

export interface MessageExchange {
  eventMessages: ChatMessage[]
  userMessage: ChatMessage
  agentMessage: ChatMessage
}

export interface VoiceExchange extends MessageExchange {
  transcript: string
}

export type PaymentStatus =
  | 'DRAFT'
  | 'READY_TO_SIGN'
  | 'AWAITING_SECOND_SIGNATURE'
  | 'ACCEPTED'
  | 'EXECUTED'
  | 'REJECTED'
  | 'UNKNOWN'

export interface PaymentRecipient {
  name: string
  unp: string
  account: string
  bankName: string
  bankBic: string
}

export interface PaymentRequisites {
  amount: Money
  currency: string
  purpose: string
  payerAccount: string
  recipient: PaymentRecipient
}

export type RequisiteField =
  | 'AMOUNT'
  | 'PURPOSE'
  | 'PAYER_ACCOUNT'
  | 'RECIPIENT_NAME'
  | 'RECIPIENT_UNP'
  | 'RECIPIENT_ACCOUNT'
  | 'RECIPIENT_BANK_NAME'
  | 'RECIPIENT_BANK_BIC'

export interface RequisiteSource {
  field: RequisiteField
  source: SourceRef
}

export interface PaymentWarning {
  code: 'INSUFFICIENT_FUNDS'
  message: string
  available: Money | null
  required: Money | null
  shortfall: Money | null
}

export type PaymentIntentStatus =
  | 'AWAITING_CONFIRMATION'
  | 'CONFIRMED'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'FAILED'

export type PaymentIntentCloseReason =
  | 'USER_CANCELLED'
  | 'SUPERSEDED'
  | 'CONFIRMATION_TIMEOUT'
  | 'OTP_ATTEMPTS_EXHAUSTED'
  | 'BANK_REJECTED'

export interface PaymentIntent {
  intentId: string
  clientId: number
  chatId: string
  status: PaymentIntentStatus
  closeReason: PaymentIntentCloseReason | null
  requisites: PaymentRequisites
  requisitesHash: string
  requisiteSources: RequisiteSource[]
  warnings: PaymentWarning[]
  documentId: number
  documentStatus: PaymentStatus
  bankReference: string | null
  otpAttemptsLeft: number
  createdAt: string
  expiresAt: string
  closedAt: string | null
}

export interface PaymentIntentState {
  intent: PaymentIntent
  eventMessages: ChatMessage[]
}

export interface ConfirmPaymentRequest {
  otp: string
  requisitesHash: string
}

export interface AccountBalance {
  account: string
  currency: string
  balance: Money
}

export interface UnavailableAccount {
  account: string
  reason: string
  message: string
}

export interface CurrencyTotal {
  currency: string
  amount: Money
}

export interface Payment {
  documentId: number
  status: PaymentStatus
  statusDescription: string | null
  documentDate: string | null
  documentNumber: string | null
  amount: Money | null
  currency: string | null
  purpose: string | null
  payerAccount: string | null
  payerUnp: string | null
  recipientName: string | null
  recipientUnp: string | null
  recipientAccount: string | null
  recipientBankName: string | null
  recipientBankBic: string | null
  recipientBankCountryCode: string | null
  paymentType: string | null
  paymentUrgency: string | null
  chargesType: string | null
  reference: string | null
  receivedAt: string | null
  executedAt: string | null
  favorite: boolean
  createdByUserId: number
}

export type OverviewSection = 'BALANCES' | 'RECENT_PAYMENTS'

export interface UnavailableSection {
  section: OverviewSection
  code: string
  message: string
}

export interface Overview {
  balances: AccountBalance[]
  unavailableAccounts: UnavailableAccount[]
  totals: CurrencyTotal[]
  recentPayments: Payment[]
  unavailableSections: UnavailableSection[]
}
