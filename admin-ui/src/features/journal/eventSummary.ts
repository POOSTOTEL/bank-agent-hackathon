import type { AuditEvent, AuditEventType } from '@/shared/api/types'
import { formatDuration } from '@/shared/format/datetime'
import { formatMoney } from '@/shared/format/money'
import { ru } from '@/shared/i18n/ru'

/** Events that make up the confirmation trail of a payment; the journal highlights them. */
const CONFIRMATION_EVENT_TYPES: ReadonlySet<AuditEventType> = new Set([
  'CONFIRMATION_REQUESTED',
  'PAYMENT_CONFIRMED',
  'PAYMENT_CANCELLED',
  'CONFIRMATION_EXPIRED',
])

export function isConfirmationEvent(type: AuditEventType): boolean {
  return CONFIRMATION_EVENT_TYPES.has(type)
}

function text(payload: Record<string, unknown>, field: string): string | null {
  const value = payload[field]
  if (typeof value === 'string' && value !== '') {
    return value
  }
  return typeof value === 'number' ? String(value) : null
}

function duration(payload: Record<string, unknown>, field: string): string | null {
  const value = payload[field]
  return typeof value === 'number' ? formatDuration(value) : null
}

function joined(parts: (string | null)[]): string {
  return parts.filter((part): part is string => part !== null).join(' · ')
}

function paymentSummary(payload: Record<string, unknown>): string {
  const amount = text(payload, 'amount')
  return joined([
    amount === null ? null : formatMoney(amount, text(payload, 'currency')),
    text(payload, 'recipientName'),
    text(payload, 'purpose'),
    text(payload, 'bankReference'),
  ])
}

/** One line describing the event; the full payload is shown separately. */
export function summarizeAuditEvent(event: AuditEvent): string {
  const payload = event.payload
  switch (event.type) {
    case 'USER_MESSAGE':
      return text(payload, 'text') ?? ''
    case 'AGENT_REPLY':
      return joined([text(payload, 'status'), text(payload, 'text')])
    case 'LLM_CALL':
      return joined([text(payload, 'model'), text(payload, 'outcome'), duration(payload, 'latencyMs')])
    case 'TOOL_CALL':
      return joined([
        text(payload, 'tool'),
        text(payload, 'status'),
        text(payload, 'summary'),
        duration(payload, 'durationMs'),
      ])
    case 'BANK_API_CALL':
      return joined([
        joined([text(payload, 'httpMethod'), text(payload, 'uriTemplate')]),
        text(payload, 'httpStatus'),
        duration(payload, 'durationMs'),
      ])
    case 'PAYMENT_DRAFT_PREPARED':
    case 'CONFIRMATION_REQUESTED':
    case 'PAYMENT_CONFIRMED':
    case 'PAYMENT_CANCELLED':
    case 'CONFIRMATION_EXPIRED':
      return paymentSummary(payload)
    case 'ERROR':
      return joined([text(payload, 'operation'), text(payload, 'message')])
  }
}

export interface PayloadEntry {
  name: string
  value: string
}

/** Payload fields as text; nested values are shown as JSON. */
export function payloadEntries(payload: Record<string, unknown>): PayloadEntry[] {
  return Object.entries(payload).map(([name, value]) => ({
    name,
    value: value === null ? ru.journal.emptyValue : typeof value === 'string' ? value : JSON.stringify(value),
  }))
}
