import { defineStore } from 'pinia'
import { ref } from 'vue'

import { useChatStore } from '@/features/chat/store/chatStore'
import { useOverviewStore } from '@/features/overview/store/overviewStore'
import { ApiError, describeError } from '@/shared/api/http'
import type { ChatMessage, PaymentIntent, PaymentIntentState, UiAction } from '@/shared/api/types'

import { displayedStatus } from '../intentView'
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
  /** Null once the intent is final: there is nothing left to poll for. */
  timer: number | null
  watchers: number
}

/** The server never reopens an intent, so a final state wins over any awaiting copy of it. */
function isFinal(intent: PaymentIntent): boolean {
  return intent.status !== 'AWAITING_CONFIRMATION'
}

const IDLE_CONFIRMATION: ConfirmationState = { phase: 'idle', message: null }

export const usePaymentStore = defineStore('payment', () => {
  const intents = ref<Record<string, PaymentIntent>>({})
  const otpDialog = ref<OtpDialogState | null>(null)
  const confirmation = ref<ConfirmationState>(IDLE_CONFIRMATION)
  const cancellingIntentId = ref<string | null>(null)
  const intentErrors = ref<Record<string, string>>({})
  /** The intent whose draft sheet is expanded over the chat, if any. */
  const draftSheetIntentId = ref<string | null>(null)

  const tracking = new Map<string, IntentTracking>()
  const reads = new Map<string, Promise<void>>()
  // A state read that started before a confirmation or a cancellation finished is stale.
  let mutationCount = 0

  /**
   * The one place that changes the state of an intent: the card in the feed, the draft bar and
   * sheet and the OTP window all read it from here. A live state (server response, agent action)
   * replaces the known one; a history snapshot only fills a gap or closes a still-awaiting copy.
   */
  function applyIntent(intent: PaymentIntent, snapshot = false): void {
    const known = intents.value[intent.intentId]
    if (known !== undefined) {
      const reopens = isFinal(known) && !isFinal(intent)
      const staleSnapshot = snapshot && !(isFinal(intent) && !isFinal(known))
      if (reopens || staleSnapshot) {
        return
      }
    }
    intents.value[intent.intentId] = intent
    if (isFinal(intent)) {
      stopPolling(intent.intentId)
    }
  }

  /** The server closes the previous awaiting intent of a chat when it prepares a new one. */
  function supersedeOthers(intent: PaymentIntent): void {
    for (const other of Object.values(intents.value)) {
      if (
        other.intentId !== intent.intentId &&
        other.chatId === intent.chatId &&
        !isFinal(other)
      ) {
        applyIntent({ ...other, status: 'CANCELLED', closeReason: 'SUPERSEDED' })
        void refreshIntent(other.intentId)
      }
    }
  }

  function applyState(state: PaymentIntentState): void {
    applyIntent(state.intent)
    if (state.eventMessages.length > 0) {
      useChatStore().appendEventMessages(state.intent.chatId, state.eventMessages)
    }
  }

  /** Intents from messages of the chat history: a state already known is newer than the snapshot. */
  function rememberIntents(messages: ChatMessage[]): void {
    for (const action of messages.flatMap((message) => message.actions)) {
      applyIntent(action.paymentIntent, true)
    }
  }

  /**
   * Actions of a reply the agent has just given. `OPEN_OTP_DIALOG` only opens the window,
   * `UPDATE_PAYMENT_STATUS` brings the new state of an intent shown before.
   */
  function handleAgentActions(actions: UiAction[]): void {
    for (const action of actions) {
      applyIntent(action.paymentIntent)
      if (action.type === 'SHOW_PAYMENT_CONFIRMATION') {
        supersedeOthers(action.paymentIntent)
      } else if (action.type === 'OPEN_OTP_DIALOG') {
        openOtpDialog(action.paymentIntent.intentId)
      }
    }
  }

  /** The draft of the chat still waiting for confirmation: the latest awaiting intent. */
  function draftFor(chatId: string | null, now: number = Date.now()): PaymentIntent | null {
    if (chatId === null) {
      return null
    }
    let latest: PaymentIntent | null = null
    for (const intent of Object.values(intents.value)) {
      if (
        intent.chatId === chatId &&
        displayedStatus(intent, now) === 'AWAITING_CONFIRMATION' &&
        (latest === null || Date.parse(intent.createdAt) >= Date.parse(latest.createdAt))
      ) {
        latest = intent
      }
    }
    return latest
  }

  /** Re-reads every intent of the chat that is still awaiting here: it may have closed meanwhile. */
  async function syncChat(chatId: string): Promise<void> {
    const awaiting = Object.values(intents.value).filter(
      (intent) => intent.chatId === chatId && !isFinal(intent),
    )
    await Promise.all(awaiting.map((intent) => refreshIntent(intent.intentId)))
  }

  /** Expands the draft sheet. The message field loses focus so the keyboard does not cover it. */
  function openDraftSheet(intentId: string): void {
    if (intents.value[intentId] === undefined) {
      return
    }
    if (document.activeElement instanceof HTMLElement) {
      document.activeElement.blur()
    }
    draftSheetIntentId.value = intentId
  }

  function closeDraftSheet(): void {
    draftSheetIntentId.value = null
  }

  /** «Подтвердить» in the sheet: the sheet gives way to the code step of the same intent. */
  function confirmFromDraftSheet(): void {
    const intentId = draftSheetIntentId.value
    if (intentId === null) {
      return
    }
    draftSheetIntentId.value = null
    openOtpDialog(intentId)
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

  /** One read per intent at a time: the card, the chat sync and the timer may ask together. */
  function refreshIntent(intentId: string): Promise<void> {
    const inFlight = reads.get(intentId)
    if (inFlight !== undefined) {
      return inFlight
    }
    const read = readIntent(intentId).finally(() => reads.delete(intentId))
    reads.set(intentId, read)
    return read
  }

  async function readIntent(intentId: string): Promise<void> {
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
    reads.delete(intentId)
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
    const intent = intents.value[intentId]
    if (intent !== undefined && isFinal(intent)) {
      tracking.set(intentId, { timer: null, watchers: 1 })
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
      stopPolling(intentId)
      tracking.delete(intentId)
    }
  }

  function stopPolling(intentId: string): void {
    const existing = tracking.get(intentId)
    if (existing !== undefined && existing.timer !== null) {
      window.clearInterval(existing.timer)
      existing.timer = null
    }
  }

  function reset(): void {
    for (const { timer } of tracking.values()) {
      if (timer !== null) {
        window.clearInterval(timer)
      }
    }
    tracking.clear()
    reads.clear()
    draftSheetIntentId.value = null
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
    draftSheetIntentId,
    rememberIntents,
    handleAgentActions,
    draftFor,
    syncChat,
    openDraftSheet,
    closeDraftSheet,
    confirmFromDraftSheet,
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
