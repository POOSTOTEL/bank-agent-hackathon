<script setup lang="ts">
import { formatDateTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { useChatStore } from '../store/chatStore'

const emit = defineEmits<{ navigate: [] }>()
const store = useChatStore()

function startNewChat(): void {
  store.startNewChat()
  emit('navigate')
}

function openChat(chatId: string): void {
  void store.openChat(chatId)
  emit('navigate')
}
</script>

<template>
  <nav class="chats" :aria-label="ru.chat.listLabel">
    <AppButton
      variant="primary"
      :disabled="store.awaitingAgent"
      data-test="new-chat"
      @click="startNewChat"
    >
      {{ ru.chat.newChat }}
    </AppButton>

    <InlineNotice v-if="store.chatsError !== null" retryable @retry="store.loadChats()">
      {{ store.chatsError }}
    </InlineNotice>
    <p v-else-if="store.chats.length === 0" class="chats__empty">{{ ru.chat.noChats }}</p>

    <ul class="chats__list">
      <li v-for="chat in store.chats" :key="chat.chatId">
        <button
          type="button"
          class="chats__item"
          :class="{ 'chats__item--active': chat.chatId === store.activeChatId }"
          :aria-current="chat.chatId === store.activeChatId ? 'true' : undefined"
          :disabled="store.awaitingAgent"
          data-test="chat-item"
          @click="openChat(chat.chatId)"
        >
          <span class="chats__title">{{ chat.title === '' ? ru.chat.untitled : chat.title }}</span>
          <time class="chats__time" :datetime="chat.updatedAt">
            {{ formatDateTime(chat.updatedAt) }}
          </time>
        </button>
      </li>
    </ul>
  </nav>
</template>

<style scoped>
.chats {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4);
}

.chats__empty {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.chats__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.chats__item {
  display: flex;
  flex-direction: column;
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-3);
  border: 1px solid transparent;
  border-radius: var(--radius-md);
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.chats__item:hover:not(:disabled) {
  background: var(--color-surface-muted);
}

.chats__item:disabled {
  cursor: not-allowed;
}

.chats__item--active {
  border-color: var(--color-accent);
  background: var(--color-accent-soft);
}

.chats__title {
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
}

.chats__time {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}
</style>
