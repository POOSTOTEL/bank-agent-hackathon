import { apiRequest } from '@/shared/api/http'
import type {
  Chat,
  ChatList,
  CreateChatRequest,
  MessageExchange,
  MessagePage,
  SendMessageRequest,
  VoiceExchange,
} from '@/shared/api/types'

export function listChats(): Promise<ChatList> {
  return apiRequest<ChatList>('GET', '/chats')
}

export function createChat(request: CreateChatRequest): Promise<Chat> {
  return apiRequest<Chat>('POST', '/chats', { json: request })
}

/** A page of the history; without `before` the latest messages are returned. */
export function listMessages(chatId: string, before?: string): Promise<MessagePage> {
  return apiRequest<MessagePage>('GET', `/chats/${encodeURIComponent(chatId)}/messages`, {
    query: { before },
  })
}

export function sendMessage(chatId: string, request: SendMessageRequest): Promise<MessageExchange> {
  return apiRequest<MessageExchange>('POST', `/chats/${encodeURIComponent(chatId)}/messages`, {
    json: request,
  })
}

export function sendVoice(
  chatId: string,
  audio: Blob,
  modelProfile: string | null,
): Promise<VoiceExchange> {
  return apiRequest<VoiceExchange>('POST', `/chats/${encodeURIComponent(chatId)}/voice`, {
    query: { modelProfile: modelProfile ?? undefined },
    binary: { body: audio, contentType: audio.type },
  })
}
