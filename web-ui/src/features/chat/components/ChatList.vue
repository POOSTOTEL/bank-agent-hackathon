<script setup lang="ts">
import { computed } from 'vue'

import { formatTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import { useTheme } from '@/shared/theme/theme'
import AppButton from '@/shared/ui/AppButton.vue'
import IconNewChat from '@/shared/ui/icons/IconNewChat.vue'
import IconTheme from '@/shared/ui/icons/IconTheme.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { groupChatsByDay } from '../chatGroups'
import { useChatStore } from '../store/chatStore'

const emit = defineEmits<{ navigate: [] }>()
const store = useChatStore()
const { theme, toggleTheme } = useTheme()
const groups = computed(() => groupChatsByDay(store.chats, new Date()))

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
  <div class="chats">
    <nav class="chats__nav" :aria-label="ru.chat.listLabel">
      <AppButton
        variant="primary"
        :disabled="store.awaitingAgent"
        data-test="history-new-chat"
        @click="startNewChat"
      >
        <IconNewChat />
        {{ ru.chat.newChat }}
      </AppButton>

      <InlineNotice v-if="store.chatsError !== null" retryable @retry="store.loadChats()">
        {{ store.chatsError }}
      </InlineNotice>
      <p v-else-if="store.chats.length === 0" class="chats__empty">{{ ru.chat.noChats }}</p>

      <section v-for="group in groups" :key="group.label" class="chats__group">
        <h3 class="chats__group-title" data-test="chat-group">{{ group.label }}</h3>
        <ul class="chats__list">
          <li v-for="chat in group.chats" :key="chat.chatId" class="chats__entry">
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
              <time class="chats__time" :datetime="chat.updatedAt">{{ formatTime(chat.updatedAt) }}</time>
            </button>
          </li>
        </ul>
      </section>
    </nav>

    <button
      type="button"
      class="chats__theme"
      :aria-pressed="theme === 'dark'"
      data-test="theme-toggle"
      @click="toggleTheme"
    >
      <IconTheme />
      {{ theme === 'dark' ? ru.theme.switchToLight : ru.theme.switchToDark }}
    </button>
  </div>
</template>

<style scoped>
.chats,
.chats__nav {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.chats__empty {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.chats__group {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.chats__group-title {
  padding: 0 var(--space-1);
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-muted);
}

.chats__list {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-radius: var(--radius-lg);
  background: var(--color-surface-muted);
}

.chats__entry + .chats__entry {
  border-top: 1px solid var(--color-border);
}

.chats__item {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-3) var(--space-4);
  border: 0;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.chats__item:hover:not(:disabled) {
  background: var(--color-accent-soft);
}

.chats__item:disabled {
  cursor: not-allowed;
}

.chats__item--active {
  background: var(--color-accent-soft);
  box-shadow: inset var(--space-1) 0 0 var(--color-accent);
}

.chats__title {
  display: -webkit-box;
  overflow: hidden;
  font-weight: var(--font-weight-medium);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
}

.chats__time {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.chats__theme {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-1);
  border: 0;
  background: transparent;
  color: var(--color-text-muted);
  font-size: var(--font-size-sm);
  cursor: pointer;
}

.chats__theme:hover {
  color: var(--color-text);
}
</style>
