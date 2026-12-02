import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { usePaymentStore } from '@/features/payment/store/paymentStore'
import { describeError, isRetryable } from '@/shared/api/http'
import type { Chat, ChatMessage, MessageExchange } from '@/shared/api/types'

import { createChat, listChats, listMessages, sendMessage, sendVoice } from '../api/chatApi'

/** The facade names a chat asynchronously after its first answer, so the list is reloaded once more later. */
const TITLE_RELOAD_DELAY_MS = 2000

export type OutgoingRequest = { kind: 'text'; text: string } | { kind: 'voice'; audio: Blob }

export interface SendFailure {
  message: string
  retryable: boolean
}

/** The user's request that has no saved answer yet: in flight, or failed and waiting for a retry. */
export interface PendingSend {
  request: OutgoingRequest
  failure: SendFailure | null
}

export const useChatStore = defineStore('chat', () => {
  const chats = ref<Chat[]>([])
  const chatsError = ref<string | null>(null)
  const activeChatId = ref<string | null>(null)
  const messages = ref<ChatMessage[]>([])
  const nextBefore = ref<string | null>(null)
  const historyLoading = ref(false)
  const historyError = ref<string | null>(null)
  const pending = ref<PendingSend | null>(null)
  /** Text of the latest incoming message, read out by the live region of the chat. */
  const announcement = ref('')

  const awaitingAgent = computed(() => pending.value !== null && pending.value.failure === null)
  const hasOlderMessages = computed(() => nextBefore.value !== null)

  async function loadChats(): Promise<void> {
    chatsError.value = null
    try {
      chats.value = (await listChats()).items
    } catch (error) {
      chatsError.value = describeError(error)
    }
  }

  function clearConversation(): void {
    messages.value = []
    nextBefore.value = null
    historyError.value = null
    pending.value = null
  }

  async function openChat(chatId: string): Promise<void> {
    if (awaitingAgent.value) {
      return
    }
    activeChatId.value = chatId
    clearConversation()
    await loadHistoryPage(chatId, undefined)
    // A draft may have been cancelled, confirmed or expired while the chat was not on screen.
    if (activeChatId.value === chatId) {
      await usePaymentStore().syncChat(chatId)
    }
  }

  /** The chat is created on the facade with its first message, so an unused chat leaves no record. */
  function startNewChat(): void {
    if (awaitingAgent.value) {
      return
    }
    activeChatId.value = null
    clearConversation()
  }

  async function loadOlderMessages(): Promise<void> {
    const chatId = activeChatId.value
    const before = nextBefore.value
    if (chatId === null || before === null || historyLoading.value) {
      return
    }
    await loadHistoryPage(chatId, before)
  }

  async function loadHistoryPage(chatId: string, before: string | undefined): Promise<void> {
    historyLoading.value = true
    historyError.value = null
    try {
      const page = await listMessages(chatId, before)
      if (activeChatId.value !== chatId) {
        return
      }
      messages.value = [...withoutKnown(page.items), ...messages.value]
      nextBefore.value = page.nextBefore
      usePaymentStore().rememberIntents(page.items)
    } catch (error) {
      if (activeChatId.value === chatId) {
        historyError.value = describeError(error)
      }
    } finally {
      historyLoading.value = false
    }
  }

  function retryHistory(): Promise<void> {
    const chatId = activeChatId.value
    if (chatId === null) {
      return Promise.resolve()
    }
    return loadHistoryPage(chatId, nextBefore.value ?? undefined)
  }

  function withoutKnown(incoming: ChatMessage[]): ChatMessage[] {
    const known = new Set(messages.value.map((message) => message.messageId))
    return incoming.filter((message) => !known.has(message.messageId))
  }

  async function ensureActiveChat(): Promise<string> {
    if (activeChatId.value !== null) {
      return activeChatId.value
    }
    const chat = await createChat({})
    chats.value = [chat, ...chats.value]
    activeChatId.value = chat.chatId
    return chat.chatId
  }

  async function submit(request: OutgoingRequest): Promise<void> {
    if (awaitingAgent.value) {
      return
    }
    pending.value = { request, failure: null }
    try {
      const chatId = await ensureActiveChat()
      const isFirstMessage = messages.value.length === 0
      const exchange = await exchangeWithAgent(chatId, request)
      pending.value = null
      if (activeChatId.value === chatId) {
        appendExchange(exchange)
      }
      void loadChats()
      if (isFirstMessage) {
        setTimeout(() => void loadChats(), TITLE_RELOAD_DELAY_MS)
      }
    } catch (error) {
      pending.value = {
        request,
        failure: { message: describeError(error), retryable: isRetryable(error) },
      }
    }
  }

  function exchangeWithAgent(chatId: string, request: OutgoingRequest): Promise<MessageExchange> {
    return request.kind === 'text'
      ? sendMessage(chatId, { text: request.text })
      : sendVoice(chatId, request.audio)
  }

  function appendExchange(exchange: MessageExchange): void {
    const incoming = [...exchange.eventMessages, exchange.userMessage, exchange.agentMessage]
    messages.value = [...messages.value, ...withoutKnown(incoming)]
    const payments = usePaymentStore()
    payments.rememberIntents(exchange.eventMessages)
    payments.handleAgentActions(exchange.agentMessage.actions)
    announcement.value = exchange.agentMessage.error?.message ?? exchange.agentMessage.text
  }

  function sendText(text: string): Promise<void> {
    const trimmed = text.trim()
    return trimmed === '' ? Promise.resolve() : submit({ kind: 'text', text: trimmed })
  }

  function sendVoiceMessage(audio: Blob): Promise<void> {
    return submit({ kind: 'voice', audio })
  }

  /** Repeats the request that did not reach the agent. */
  function retryFailedSend(): Promise<void> {
    const failed = pending.value
    if (failed === null || failed.failure === null) {
      return Promise.resolve()
    }
    return submit(failed.request)
  }

  function discardFailedSend(): void {
    if (pending.value?.failure != null) {
      pending.value = null
    }
  }

  /** Sends again the user's text that the given failed agent reply answered. */
  function retryTurn(agentMessageId: string): Promise<void> {
    const failedIndex = messages.value.findIndex((message) => message.messageId === agentMessageId)
    const request = messages.value
      .slice(0, Math.max(failedIndex, 0))
      .reverse()
      .find((message) => message.role === 'USER')
    return request === undefined ? Promise.resolve() : sendText(request.text)
  }

  /** Messages the agent added to the chat outside a turn: confirmation, cancellation, expiry. */
  function appendEventMessages(chatId: string, eventMessages: ChatMessage[]): void {
    if (activeChatId.value !== chatId) {
      return
    }
    const fresh = withoutKnown(eventMessages)
    const latest = fresh[fresh.length - 1]
    if (latest !== undefined) {
      messages.value = [...messages.value, ...fresh]
      announcement.value = latest.text
    }
  }

  function reset(): void {
    chats.value = []
    chatsError.value = null
    activeChatId.value = null
    historyLoading.value = false
    announcement.value = ''
    clearConversation()
  }

  return {
    chats,
    chatsError,
    activeChatId,
    messages,
    historyLoading,
    historyError,
    pending,
    announcement,
    awaitingAgent,
    hasOlderMessages,
    loadChats,
    openChat,
    startNewChat,
    loadOlderMessages,
    retryHistory,
    sendText,
    sendVoiceMessage,
    retryFailedSend,
    discardFailedSend,
    retryTurn,
    appendEventMessages,
    reset,
  }
})
