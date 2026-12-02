import { defineStore } from 'pinia'
import { ref } from 'vue'

import { useChatStore } from '@/features/chat/store/chatStore'
import { useOverviewStore } from '@/features/overview/store/overviewStore'
import { ApiError, describeError } from '@/shared/api/http'
import type { ChatMessage, PaymentIntent, PaymentIntentState, UiAction } from '@/shared/api/types'

import { cancelPaymentIntent, confirmPaymentIntent, getPaymentIntent } from '../api/paymentApi'

export const INTENT_POLL_INTERVAL_MS = 5000

const OTP_INVALID_CODE = 'OTP_INVALID'
/** After these codes the intent can no longer be confirmed, so its real state is re-read. */
const INTENT_CLOSING_CODES = new Set([
  'INTENT_EXPIRED',
  'INTENT_ALREADY_FINAL',
  'REQUISITES_MISMATCH',
  'DOCUMENT_STATE_CONFLICT',
])

export type ConfirmationPhase = 'idle' | 'checking' | 'invalidCode' | 'error'

export interface ConfirmationState {
  phase: ConfirmationPhase
  /** Text of the server; for a wrong code it already says how many attempts are left. */
  message: string | null
}

/** The intent shown in the OTP window together with the hash of the requisites it displayed. */
export interface OtpDialogState {
  intentId: string
  requisitesHash: string
}

interface IntentTracking {
  timer: number
  watchers: number
}

const IDLE_CONFIRMATION: ConfirmationState = { phase: 'idle', message: null }

export const usePaymentStore = defineStore('payment', () => {
  const intents = ref<Record<string, PaymentIntent>>({})
  const otpDialog = ref<OtpDialogState | null>(null)
  const confirmation = ref<ConfirmationState>(IDLE_CONFIRMATION)
  const cancellingIntentId = ref<string | null>(null)
  const intentErrors = ref<Record<string, string>>({})

  const tracking = new Map<string, IntentTracking>()
  // A state read that started before a confirmation or a cancellation finished is stale.
  let mutationCount = 0

  function applyState(state: PaymentIntentState): void {
    intents.value[state.intent.intentId] = state.intent
    if (state.eventMessages.length > 0) {
      useChatStore().appendEventMessages(state.intent.chatId, state.eventMessages)
    }
  }

  /** Intents from messages of the chat history: a state already known is newer than the snapshot. */
  function rememberIntents(messages: ChatMessage[]): void {
    for (const action of messages.flatMap((message) => message.actions)) {
      const intent = action.paymentIntent
      if (intents.value[intent.intentId] === undefined) {
        intents.value[intent.intentId] = intent
      }
    }
  }

  /** Actions of a reply the agent has just given. `OPEN_OTP_DIALOG` only opens the window. */
  function handleAgentActions(actions: UiAction[]): void {
    for (const action of actions) {
      intents.value[action.paymentIntent.intentId] = action.paymentIntent
      if (action.type === 'OPEN_OTP_DIALOG') {
        openOtpDialog(action.paymentIntent.intentId)
      }
    }
  }

  function openOtpDialog(intentId: string): void {
    const intent = intents.value[intentId]
    if (intent === undefined || intent.status !== 'AWAITING_CONFIRMATION') {
      return
    }
    otpDialog.value = { intentId, requisitesHash: intent.requisitesHash }
    confirmation.value = IDLE_CONFIRMATION
  }

  function closeOtpDialog(): void {
    otpDialog.value = null
    if (confirmation.value.phase !== 'checking') {
      confirmation.value = IDLE_CONFIRMATION
    }
  }

  async function refreshIntent(intentId: string): Promise<void> {
    const startedAt = mutationCount
    try {
      const state = await getPaymentIntent(intentId)
      if (startedAt === mutationCount) {
        applyState(state)
        delete intentErrors.value[intentId]
      }
    } catch (error) {
      intentErrors.value[intentId] = describeError(error)
    }
  }

  /**
   * Signs the payment. The only caller is the click handler of the button in the OTP window;
   * a second call while the first one is in flight is ignored.
   */
  async function confirmPayment(otp: string): Promise<void> {
    const dialog = otpDialog.value
    if (dialog === null || confirmation.value.phase === 'checking') {
      return
    }
    confirmation.value = { phase: 'checking', message: null }
    mutationCount += 1
    try {
      const state = await confirmPaymentIntent(dialog.intentId, {
        otp,
        requisitesHash: dialog.requisitesHash,
      })
      applyState(state)
      confirmation.value = IDLE_CONFIRMATION
      void useOverviewStore().followPayment(state.intent.documentId)
    } catch (error) {
      await handleConfirmationError(dialog.intentId, error)
    } finally {
      mutationCount += 1
    }
  }

  async function handleConfirmationError(intentId: string, error: unknown): Promise<void> {
    const message = describeError(error)
    if (error instanceof ApiError && error.code === OTP_INVALID_CODE) {
      const attemptsLeft = error.problem.attemptsLeft ?? null
      confirmation.value = { phase: 'invalidCode', message }
      if (attemptsLeft === 0) {
        await reloadAfterMutation(intentId)
      } else if (attemptsLeft !== null && intents.value[intentId] !== undefined) {
        intents.value[intentId].otpAttemptsLeft = attemptsLeft
      }
      return
    }
    confirmation.value = { phase: 'error', message }
    if (error instanceof ApiError && INTENT_CLOSING_CODES.has(error.code)) {
      await reloadAfterMutation(intentId)
    }
  }

  async function reloadAfterMutation(intentId: string): Promise<void> {
    mutationCount += 1
    await refreshIntent(intentId)
  }

  async function cancelPayment(intentId: string): Promise<void> {
    if (cancellingIntentId.value !== null) {
      return
    }
    cancellingIntentId.value = intentId
    mutationCount += 1
    try {
      applyState(await cancelPaymentIntent(intentId))
      delete intentErrors.value[intentId]
    } catch (error) {
      intentErrors.value[intentId] = describeError(error)
      if (error instanceof ApiError && INTENT_CLOSING_CODES.has(error.code)) {
        await reloadAfterMutation(intentId)
      }
    } finally {
      mutationCount += 1
      cancellingIntentId.value = null
    }
  }

  async function pollIntent(intentId: string): Promise<void> {
    if (intents.value[intentId]?.status === 'AWAITING_CONFIRMATION') {
      await refreshIntent(intentId)
    }
  }

  /** Re-reads the intent now and then every few seconds while it awaits confirmation. */
  function startTracking(intentId: string): void {
    const existing = tracking.get(intentId)
    if (existing !== undefined) {
      existing.watchers += 1
      return
    }
    const timer = window.setInterval(() => void pollIntent(intentId), INTENT_POLL_INTERVAL_MS)
    tracking.set(intentId, { timer, watchers: 1 })
    void pollIntent(intentId)
  }

  function stopTracking(intentId: string): void {
    const existing = tracking.get(intentId)
    if (existing === undefined) {
      return
    }
    existing.watchers -= 1
    if (existing.watchers === 0) {
      window.clearInterval(existing.timer)
      tracking.delete(intentId)
    }
  }

  function reset(): void {
    for (const { timer } of tracking.values()) {
      window.clearInterval(timer)
    }
    tracking.clear()
    intents.value = {}
    otpDialog.value = null
    confirmation.value = IDLE_CONFIRMATION
    cancellingIntentId.value = null
    intentErrors.value = {}
  }

  return {
    intents,
    otpDialog,
    confirmation,
    cancellingIntentId,
    intentErrors,
    rememberIntents,
    handleAgentActions,
    openOtpDialog,
    closeOtpDialog,
    refreshIntent,
    confirmPayment,
    cancelPayment,
    startTracking,
    stopTracking,
    reset,
  }
})
