import type {
  PaymentIntent,
  PaymentIntentStatus,
  RequisiteField,
  RequisiteSource,
  SourceRef,
} from '@/shared/api/types'
import { describeSource } from '@/shared/format/source'
import { ru } from '@/shared/i18n/ru'
import type { StatusTone } from '@/shared/ui/StatusDot.vue'

/**
 * Status to show. An awaiting intent whose deadline has passed is shown as expired at once,
 * without waiting for the next state request.
 */
export function displayedStatus(intent: PaymentIntent, now: number): PaymentIntentStatus {
  if (intent.status === 'AWAITING_CONFIRMATION' && Date.parse(intent.expiresAt) <= now) {
    return 'EXPIRED'
  }
  return intent.status
}

/** What happened to the intent, for the card and the OTP window. */
export function statusExplanation(intent: PaymentIntent, status: PaymentIntentStatus): string {
  if (status === 'CANCELLED' || status === 'FAILED') {
    return intent.closeReason === null
      ? ru.payment.statusText[status]
      : ru.payment.closeReason[intent.closeReason]
  }
  return ru.payment.statusText[status]
}

/** Colour of the status dot: the same scale as the bank's document lists. */
export function statusTone(status: PaymentIntentStatus): StatusTone {
  switch (status) {
    case 'AWAITING_CONFIRMATION':
      return 'pending'
    case 'CONFIRMED':
      return 'success'
    case 'CANCELLED':
    case 'EXPIRED':
      return 'muted'
    case 'FAILED':
      return 'danger'
  }
}

export interface RequisiteSourceGroup {
  fields: RequisiteField[]
  description: string
}

function sourceKey(source: SourceRef): string {
  return [source.type, source.api, source.entityId, source.reference].join('|')
}

/** Requisites that came from the same place are listed together. */
export function groupRequisiteSources(sources: RequisiteSource[]): RequisiteSourceGroup[] {
  const groups = new Map<string, RequisiteSourceGroup>()
  for (const { field, source } of sources) {
    const key = sourceKey(source)
    const group = groups.get(key)
    if (group === undefined) {
      groups.set(key, { fields: [field], description: describeSource(source) })
    } else {
      group.fields.push(field)
    }
  }
  return [...groups.values()]
}
