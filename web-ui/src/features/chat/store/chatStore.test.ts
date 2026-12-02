import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { usePaymentStore } from '@/features/payment/store/paymentStore'
import { ru } from '@/shared/i18n/ru'
import type { MessageExchange } from '@/shared/api/types'
import { deferred, FakeServer, gatewayPage, ok, type FakeResponse } from '@/test/fakeServer'
import {
  chat,
  CHAT_ID,
  exchange,
  intentState,
  message,
  NOW,
  paymentIntent,
  userMessage,
} from '@/test/fixtures'

import { useChatStore } from './chatStore'

const MESSAGES_PATH = /^\/chats\/[^/]+\/messages$/

describe('chatStore', () => {
  let server: FakeServer

  beforeEach(() => {
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
    server.on('GET', /^\/chats$/, ok({ items: [chat()] }))
    server.on('POST', /^\/chats$/, ok(chat(), 201))
  })

  it('createsChatWithFirstMessageAndAppendsExchange', async () => {
    server.on('POST', MESSAGES_PATH, ok(exchange('Какие у меня счета?', { text: 'У вас 2 счёта.' })))
    const store = useChatStore()

    await store.sendText('  Какие у меня счета?  ')

    expect(server.sent('POST', /^\/chats$/)).toHaveLength(1)
    expect(server.sent('POST', MESSAGES_PATH)[0]?.path).toBe(`/chats/${CHAT_ID}/messages`)
    expect(server.sent('POST', MESSAGES_PATH)[0]?.body).toEqual({
      text: 'Какие у меня счета?',
    })
    expect(store.activeChatId).toBe(CHAT_ID)
    expect(store.messages.map((item) => item.text)).toEqual(['Какие у меня счета?', 'У вас 2 счёта.'])
    expect(store.announcement).toBe('У вас 2 счёта.')
    expect(store.pending).toBeNull()
  })

  describe('title reload', () => {
    beforeEach(() => vi.useFakeTimers())
    afterEach(() => vi.useRealTimers())

    it('reloadsChatListTwoSecondsAfterFirstAnswerOnly', async () => {
      server.on('POST', MESSAGES_PATH, ok(exchange('Привет', { text: 'Здравствуйте.' })))
      const store = useChatStore()
      const listRequests = () => server.sent('GET', /^\/chats$/).length

      await store.sendText('Привет')
      await vi.advanceTimersByTimeAsync(0)
      const afterAnswer = listRequests()
      await vi.advanceTimersByTimeAsync(1999)
      expect(listRequests()).toBe(afterAnswer)
      await vi.advanceTimersByTimeAsync(1)
      expect(listRequests()).toBe(afterAnswer + 1)

      await store.sendText('Ещё')
      await vi.advanceTimersByTimeAsync(5000)
      expect(listRequests()).toBe(afterAnswer + 2)
    })
  })

  it('ignoresBlankText', async () => {
    const store = useChatStore()

    await store.sendText('   ')

    expect(server.requests).toHaveLength(0)
  })

  it('showsAgentIsThinkingAndIgnoresSecondSendWhileWaiting', async () => {
    const reply = deferred<FakeResponse>()
    server.on('POST', MESSAGES_PATH, () => reply.promise)
    const store = useChatStore()

    const first = store.sendText('Первый')
    await Promise.resolve()
    expect(store.awaitingAgent).toBe(true)
    await store.sendText('Второй')
    reply.resolve(ok(exchange('Первый')))
    await first

    expect(server.sent('POST', MESSAGES_PATH)).toHaveLength(1)
    expect(store.awaitingAgent).toBe(false)
  })

  it('keepsFailedRequestWithReadableMessageAndRetriesIt', async () => {
    let replies: FakeResponse[] = [gatewayPage(502), ok(exchange('Остатки'))]
    server.on('POST', MESSAGES_PATH, () => {
      const [next, ...rest] = replies
      replies = rest
      return next ?? gatewayPage(502)
    })
    const store = useChatStore()

    await store.sendText('Остатки')

    expect(store.pending).toEqual({
      request: { kind: 'text', text: 'Остатки' },
      failure: { message: ru.errors.GATEWAY_UNAVAILABLE, retryable: true },
    })
    expect(store.awaitingAgent).toBe(false)
    expect(store.messages).toHaveLength(0)

    await store.retryFailedSend()

    const sent = server.sent('POST', MESSAGES_PATH)
    expect(sent).toHaveLength(2)
    expect(sent[1]?.body).toEqual(sent[0]?.body)
    expect(server.sent('POST', /^\/chats$/)).toHaveLength(1)
    expect(store.pending).toBeNull()
    expect(store.messages).toHaveLength(2)
  })

  it('discardsFailedRequest', async () => {
    server.on('POST', MESSAGES_PATH, gatewayPage(504))
    const store = useChatStore()
    await store.sendText('Остатки')

    store.discardFailedSend()

    expect(store.pending).toBeNull()
  })

  it('retriesTurnBySendingTheUserTextItAnswered', async () => {
    server.on('POST', MESSAGES_PATH, ok(exchange('Остатки', {}, '2')))
    const store = useChatStore()
    store.activeChatId = CHAT_ID
    store.messages = [
      userMessage('Остатки'),
      message({ status: 'FAILED', error: { code: 'LLM_UNAVAILABLE', message: 'Модель недоступна.', retryable: true } }),
    ]

    await store.retryTurn('m-agent-1')

    expect(server.sent('POST', MESSAGES_PATH)[0]?.body).toEqual({ text: 'Остатки' })
  })

  it('loadsLatestPageThenOlderPagePrependedWithoutDuplicates', async () => {
    server.on('GET', MESSAGES_PATH, (request) =>
      request.query.get('before') === null
        ? ok({ items: [userMessage('Новое', 'm-3'), message({ messageId: 'm-4' })], nextBefore: 'cursor-1' })
        : ok({ items: [userMessage('Старое', 'm-1'), userMessage('Новое', 'm-3')], nextBefore: null }),
    )
    const store = useChatStore()

    await store.openChat(CHAT_ID)
    expect(store.hasOlderMessages).toBe(true)

    await store.loadOlderMessages()

    expect(server.sent('GET', MESSAGES_PATH)[1]?.query.get('before')).toBe('cursor-1')
    expect(store.messages.map((item) => item.messageId)).toEqual(['m-1', 'm-3', 'm-4'])
    expect(store.hasOlderMessages).toBe(false)

    await store.loadOlderMessages()
    expect(server.sent('GET', MESSAGES_PATH)).toHaveLength(2)
  })

  it('reportsHistoryErrorAndRetriesSamePage', async () => {
    let fail = true
    server.on('GET', MESSAGES_PATH, () =>
      fail ? gatewayPage(502) : ok({ items: [userMessage('Привет')], nextBefore: null }),
    )
    const store = useChatStore()

    await store.openChat(CHAT_ID)
    expect(store.historyError).toBe(ru.errors.GATEWAY_UNAVAILABLE)

    fail = false
    await store.retryHistory()

    expect(store.historyError).toBeNull()
    expect(store.messages).toHaveLength(1)
  })

  it('passesPaymentActionsToPaymentStoreWithoutConfirming', async () => {
    const intent = paymentIntent()
    const reply: MessageExchange = exchange('Подтверди платёж', {
      actions: [{ type: 'OPEN_OTP_DIALOG', paymentIntent: intent }],
    })
    server.on('POST', MESSAGES_PATH, ok(reply))
    const store = useChatStore()

    await store.sendText('Подтверди платёж')

    const payments = usePaymentStore()
    expect(payments.intents[intent.intentId]).toEqual(intent)
    expect(payments.otpDialog).toEqual({ intentId: intent.intentId, requisitesHash: intent.requisitesHash })
    expect(server.sent('POST', /confirm$/)).toHaveLength(0)
  })

  it('reopeningAChatReReadsItsAwaitingDraftFromTheServer', async () => {
    const shown = paymentIntent()
    server.on('GET', MESSAGES_PATH, ok({
      items: [message({ actions: [{ type: 'SHOW_PAYMENT_CONFIRMATION', paymentIntent: shown }] })],
      nextBefore: null,
    }))
    server.on('GET', /^\/payment-intents\/[^/]+$/, ok(intentState({ ...shown, status: 'CANCELLED', closeReason: 'USER_CANCELLED' })))
    const store = useChatStore()
    const payments = usePaymentStore()

    await store.openChat(CHAT_ID)

    expect(server.sent('GET', /^\/payment-intents\//)).toHaveLength(1)
    expect(payments.intents[shown.intentId]?.status).toBe('CANCELLED')
    expect(payments.draftFor(CHAT_ID)).toBeNull()
  })

  it('agentStatusUpdateClosesTheShownDraft', async () => {
    vi.useFakeTimers({ now: NOW, toFake: ['Date'] })
    const shown = paymentIntent()
    server.on('POST', MESSAGES_PATH, ok(exchange('Повтори платёж', {
      actions: [{ type: 'SHOW_PAYMENT_CONFIRMATION', paymentIntent: shown }],
    })))
    const store = useChatStore()
    const payments = usePaymentStore()
    await store.sendText('Повтори платёж')
    expect(payments.draftFor(CHAT_ID)?.intentId).toBe(shown.intentId)

    server.on('POST', MESSAGES_PATH, ok(exchange('Отмени этот платёж', {
      actions: [{ type: 'UPDATE_PAYMENT_STATUS', paymentIntent: { ...shown, status: 'CANCELLED', closeReason: 'USER_CANCELLED' } }],
    }, '2')))
    await store.sendText('Отмени этот платёж')

    expect(payments.intents[shown.intentId]?.status).toBe('CANCELLED')
    expect(payments.draftFor(CHAT_ID)).toBeNull()
    vi.useRealTimers()
  })
})
