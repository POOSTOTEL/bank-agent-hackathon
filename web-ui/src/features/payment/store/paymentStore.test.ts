import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { PaymentIntent, UiAction } from '@/shared/api/types'
import { FakeServer, ok } from '@/test/fakeServer'
import { CHAT_ID, INTENT_ID, intentState, message, NOW, paymentIntent } from '@/test/fixtures'

import { INTENT_POLL_INTERVAL_MS, usePaymentStore } from './paymentStore'

const INTENT_PATH = /^\/payment-intents\/[^/]+$/
const OTHER_CHAT_ID = 'c0a8012e-0000-4000-8000-000000000009'

function cancelled(intent: PaymentIntent = paymentIntent()): PaymentIntent {
  return { ...intent, status: 'CANCELLED', closeReason: 'USER_CANCELLED', closedAt: '2026-05-20T10:01:00Z' }
}

function action(type: UiAction['type'], intent: PaymentIntent): UiAction {
  return { type, paymentIntent: intent }
}

describe('paymentStore', () => {
  let server: FakeServer
  let serverState: Record<string, PaymentIntent>

  beforeEach(() => {
    vi.useFakeTimers({ now: NOW })
    setActivePinia(createPinia())
    serverState = {}
    server = new FakeServer()
    server.install()
    server.on('GET', INTENT_PATH, (request) => {
      const intentId = request.path.split('/').pop() ?? ''
      return ok(intentState(serverState[intentId] ?? paymentIntent({ intentId })))
    })
  })

  afterEach(() => {
    usePaymentStore().reset()
    vi.useRealTimers()
  })

  it('updatePaymentStatusActionClosesTheDraftOfTheChat', () => {
    const store = usePaymentStore()
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())])
    expect(store.draftFor(CHAT_ID)?.intentId).toBe(INTENT_ID)
    store.openOtpDialog(INTENT_ID)

    store.handleAgentActions([action('UPDATE_PAYMENT_STATUS', cancelled())])

    expect(store.intents[INTENT_ID]?.status).toBe('CANCELLED')
    expect(store.draftFor(CHAT_ID)).toBeNull()
    // The window stays on the same intent and shows its final status instead of the code field.
    expect(store.otpDialog?.intentId).toBe(INTENT_ID)
  })

  it('finalStatusIsNeverReplacedByAnOlderAwaitingSnapshot', () => {
    const store = usePaymentStore()
    store.handleAgentActions([action('UPDATE_PAYMENT_STATUS', cancelled())])

    store.rememberIntents([
      message({ actions: [action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())] }),
    ])
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())])

    expect(store.intents[INTENT_ID]?.status).toBe('CANCELLED')
  })

  it('historyAppliesTheLatestStatusUpdateOverTheShownCard', () => {
    const store = usePaymentStore()

    store.rememberIntents([
      message({ messageId: 'm-1', actions: [action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())] }),
      message({ messageId: 'm-2', actions: [action('UPDATE_PAYMENT_STATUS', cancelled())] }),
    ])

    expect(store.intents[INTENT_ID]?.status).toBe('CANCELLED')
    expect(store.draftFor(CHAT_ID)).toBeNull()
  })

  it('newDraftSupersedesThePreviousDraftOfTheSameChatOnly', async () => {
    const store = usePaymentStore()
    const first = paymentIntent({ intentId: 'intent-a' })
    const elsewhere = paymentIntent({ intentId: 'intent-b', chatId: OTHER_CHAT_ID })
    const next = paymentIntent({ intentId: 'intent-c', createdAt: '2026-05-20T10:00:30Z' })
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', first)])
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', elsewhere)])
    store.openOtpDialog('intent-a')
    serverState['intent-a'] = { ...first, status: 'CANCELLED', closeReason: 'SUPERSEDED' }

    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', next)])

    expect(store.intents['intent-a']?.status).toBe('CANCELLED')
    expect(store.intents['intent-a']?.closeReason).toBe('SUPERSEDED')
    expect(store.intents['intent-b']?.status).toBe('AWAITING_CONFIRMATION')
    expect(store.draftFor(CHAT_ID)?.intentId).toBe('intent-c')
    expect(store.draftFor(OTHER_CHAT_ID)?.intentId).toBe('intent-b')
    await vi.runOnlyPendingTimersAsync()
    // The replaced intent is re-read so the card matches the server.
    expect(server.sent('GET', /^\/payment-intents\/intent-a$/)).toHaveLength(1)
  })

  it('stopsPollingAnIntentOnceItIsFinal', async () => {
    const store = usePaymentStore()
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())])
    store.startTracking(INTENT_ID)
    await vi.advanceTimersByTimeAsync(0)
    const before = server.sent('GET', INTENT_PATH).length

    store.handleAgentActions([action('UPDATE_PAYMENT_STATUS', cancelled())])
    await vi.advanceTimersByTimeAsync(INTENT_POLL_INTERVAL_MS * 3)

    expect(server.sent('GET', INTENT_PATH)).toHaveLength(before)
    expect(vi.getTimerCount()).toBe(0)
    store.stopTracking(INTENT_ID)
  })

  it('syncChatReReadsAwaitingIntentsOfThatChat', async () => {
    const store = usePaymentStore()
    store.rememberIntents([
      message({
        actions: [
          action('SHOW_PAYMENT_CONFIRMATION', paymentIntent({ intentId: 'intent-a' })),
          action('SHOW_PAYMENT_CONFIRMATION', cancelled(paymentIntent({ intentId: 'intent-d' }))),
          action(
            'SHOW_PAYMENT_CONFIRMATION',
            paymentIntent({ intentId: 'intent-b', chatId: OTHER_CHAT_ID }),
          ),
        ],
      }),
    ])
    serverState['intent-a'] = cancelled(paymentIntent({ intentId: 'intent-a' }))

    await store.syncChat(CHAT_ID)

    expect(server.sent('GET', INTENT_PATH).map((request) => request.path)).toEqual([
      '/payment-intents/intent-a',
    ])
    expect(store.intents['intent-a']?.status).toBe('CANCELLED')
    expect(store.draftFor(CHAT_ID)).toBeNull()
  })

  it('readsTheSameIntentOnceWhileARequestIsInFlight', async () => {
    const store = usePaymentStore()
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())])

    await Promise.all([store.refreshIntent(INTENT_ID), store.refreshIntent(INTENT_ID)])

    expect(server.sent('GET', INTENT_PATH)).toHaveLength(1)
  })

  it('draftForIgnoresAnAwaitingIntentWhoseDeadlinePassed', () => {
    const store = usePaymentStore()
    store.handleAgentActions([
      action('SHOW_PAYMENT_CONFIRMATION', paymentIntent({ expiresAt: '2026-05-20T09:59:00Z' })),
    ])

    expect(store.draftFor(CHAT_ID, NOW)).toBeNull()
    expect(store.draftFor(null)).toBeNull()
  })

  it('confirmFromDraftSheetClosesTheSheetAndOpensTheCodeStep', () => {
    const store = usePaymentStore()
    store.handleAgentActions([action('SHOW_PAYMENT_CONFIRMATION', paymentIntent())])
    const input = document.createElement('textarea')
    document.body.append(input)
    input.focus()

    store.openDraftSheet(INTENT_ID)
    expect(store.draftSheetIntentId).toBe(INTENT_ID)
    expect(document.activeElement).not.toBe(input)

    store.confirmFromDraftSheet()
    expect(store.draftSheetIntentId).toBeNull()
    expect(store.otpDialog?.intentId).toBe(INTENT_ID)
    input.remove()
  })
})
