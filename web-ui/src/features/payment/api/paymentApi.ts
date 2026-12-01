import { apiRequest } from '@/shared/api/http'
import type { ConfirmPaymentRequest, PaymentIntentState } from '@/shared/api/types'

export function getPaymentIntent(intentId: string): Promise<PaymentIntentState> {
  return apiRequest<PaymentIntentState>('GET', `/payment-intents/${encodeURIComponent(intentId)}`)
}

export function confirmPaymentIntent(
  intentId: string,
  request: ConfirmPaymentRequest,
): Promise<PaymentIntentState> {
  return apiRequest<PaymentIntentState>(
    'POST',
    `/payment-intents/${encodeURIComponent(intentId)}/confirm`,
    { json: request },
  )
}

export function cancelPaymentIntent(intentId: string): Promise<PaymentIntentState> {
  return apiRequest<PaymentIntentState>(
    'POST',
    `/payment-intents/${encodeURIComponent(intentId)}/cancel`,
  )
}
