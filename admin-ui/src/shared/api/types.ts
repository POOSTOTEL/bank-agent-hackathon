/** RFC 9457 ProblemDetail as admin-facade returns it (contracts/openapi/admin.yaml). */
export interface Problem {
  status: number
  code: string
  detail: string
}

/** Decimal string such as `"1250.00"`; never converted to a number. */
export type Money = string

export type HealthState = 'UP' | 'DOWN'

export interface ServiceHealth {
  service: string
  state: HealthState
  latencyMs: number
}

export const AUDIT_EVENT_TYPES = [
  'USER_MESSAGE',
  'AGENT_REPLY',
  'LLM_CALL',
  'TOOL_CALL',
  'BANK_API_CALL',
  'PAYMENT_DRAFT_PREPARED',
  'CONFIRMATION_REQUESTED',
  'PAYMENT_CONFIRMED',
  'PAYMENT_CANCELLED',
  'CONFIRMATION_EXPIRED',
  'ERROR',
] as const

export type AuditEventType = (typeof AUDIT_EVENT_TYPES)[number]

export interface AuditEvent {
  eventId: string
  occurredAt: string
  service: string
  type: AuditEventType
  clientId: number | null
  userId: number | null
  chatId: string | null
  turnId: string | null
  traceId: string | null
  payload: Record<string, unknown>
}

export interface AuditEventPage {
  items: AuditEvent[]
  nextCursor: string | null
}

export interface AuditEventQuery {
  clientId?: string
  chatId?: string
  turnId?: string
  traceId?: string
  type?: AuditEventType
  from?: string
  to?: string
  cursor?: string
}

export type StepStatus = 'SUCCEEDED' | 'FAILED'

export interface ToolError {
  code: string
  message: string
  retryable: boolean
  details: Record<string, unknown>
}

export interface TurnStep {
  stepId: string
  number: number
  type: 'TEXT_NORMALIZATION' | 'TOOL_CALL' | 'FINAL_ANSWER' | 'CLARIFICATION' | 'DIALOG_EVENT'
  tool: string | null
  arguments: Record<string, unknown>
  summary: string | null
  status: StepStatus
  error: ToolError | null
  durationMs: number
}

export interface TurnTrace {
  turnId: string
  chatId: string | null
  clientId: number | null
  status: string
  steps: TurnStep[]
  calls: AuditEvent[]
  auditPending: boolean
}

export type ToolMode = 'NATIVE' | 'JSON'

export interface ModelProfile {
  id: string
  model: string
  toolMode: ToolMode
  inputPricePerMillionTokens: Money | null
  outputPricePerMillionTokens: Money | null
  priceCurrency: string | null
}

export interface ModelProfileList {
  items: ModelProfile[]
  defaultProfile: string
}

export interface EvalRunRequest {
  profiles: string[]
}

export type EvalRunStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED'

export type FinalKind = 'ANSWER' | 'CLARIFICATION'

export interface EvalScenarioResult {
  scenarioId: string
  utterance: string
  expectedTool: string | null
  expectedFinalKind: FinalKind | null
  actualTool: string | null
  actualFinalKind: FinalKind | null
  toolMatched: boolean
  argumentsMatched: boolean
  latencyMs: number
  errorCode: string | null
}

export interface EvalModelResult {
  profile: string
  model: string
  scenarioCount: number
  toolAccuracy: number
  argumentAccuracy: number
  latencyP50Ms: number
  latencyP95Ms: number
  promptTokens: number
  completionTokens: number
  cost: Money | null
  costCurrency: string | null
  failures: number
  scenarios: EvalScenarioResult[]
}

export interface EvalRun {
  runId: string
  status: EvalRunStatus
  profiles: string[]
  scenarioCount: number
  startedAt: string
  finishedAt: string | null
  results: EvalModelResult[]
  failureReason: string | null
}

export interface EvalRunList {
  items: EvalRun[]
}
