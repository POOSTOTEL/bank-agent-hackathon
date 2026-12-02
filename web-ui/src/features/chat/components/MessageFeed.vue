<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'

import { formatTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { useChatStore } from '../store/chatStore'
import AgentMessage from './AgentMessage.vue'
import EmptyChat from './EmptyChat.vue'
import UserMessage from './UserMessage.vue'

const LOAD_OLDER_SCROLL_THRESHOLD_PX = 48

const store = useChatStore()
const scroller = ref<HTMLElement | null>(null)

const lastMessageId = computed(() => store.messages[store.messages.length - 1]?.messageId)
const isEmpty = computed(
  () =>
    store.messages.length === 0 &&
    store.pending === null &&
    !store.historyLoading &&
    store.historyError === null,
)
const pendingText = computed(() => {
  const request = store.pending?.request
  if (request === undefined) {
    return ''
  }
  return request.kind === 'text' ? request.text : ru.chat.voiceMessage
})

async function scrollToLatest(): Promise<void> {
  await nextTick()
  if (scroller.value !== null) {
    scroller.value.scrollTop = scroller.value.scrollHeight
  }
}

/** Older messages are added above; the visible ones must stay where the user reads them. */
async function loadOlder(): Promise<void> {
  const element = scroller.value
  if (element === null) {
    return
  }
  const heightBefore = element.scrollHeight
  await store.loadOlderMessages()
  await nextTick()
  element.scrollTop += element.scrollHeight - heightBefore
}

function onScroll(): void {
  const element = scroller.value
  if (
    element !== null &&
    element.scrollTop <= LOAD_OLDER_SCROLL_THRESHOLD_PX &&
    store.hasOlderMessages &&
    !store.historyLoading
  ) {
    void loadOlder()
  }
}

watch([lastMessageId, () => store.pending], scrollToLatest)
onMounted(scrollToLatest)
</script>

<template>
  <div ref="scroller" class="feed" data-test="feed" @scroll.passive="onScroll">
    <div class="feed__content">
      <AppButton
        v-if="store.hasOlderMessages"
        variant="ghost"
        :busy="store.historyLoading"
        data-test="load-older"
        @click="loadOlder"
      >
        {{ ru.chat.loadOlder }}
      </AppButton>
      <p v-else-if="store.historyLoading" class="feed__status" role="status">
        {{ ru.common.loading }}
      </p>
      <InlineNotice
        v-if="store.historyError !== null"
        retryable
        data-test="history-error"
        @retry="store.retryHistory()"
      >
        {{ store.historyError }}
      </InlineNotice>

      <EmptyChat v-if="isEmpty" @pick="store.sendText($event)" />

      <ol v-else class="feed__list" :aria-label="ru.chat.feedLabel">
        <li v-for="message in store.messages" :key="message.messageId" class="feed__item">
          <UserMessage
            v-if="message.role === 'USER'"
            :text="message.text"
            :voice="message.channel === 'VOICE'"
            :time="formatTime(message.createdAt)"
          />
          <AgentMessage
            v-else
            :message="message"
            :retry-allowed="message.messageId === lastMessageId && store.pending === null"
            @retry="store.retryTurn(message.messageId)"
          />
        </li>

        <li v-if="store.pending !== null" class="feed__item">
          <UserMessage
            :text="pendingText"
            :voice="store.pending.request.kind === 'voice'"
            :time="null"
          />
          <div v-if="store.pending.failure !== null" class="feed__failure">
            <InlineNotice
              :retryable="store.pending.failure.retryable"
              data-test="send-failure"
              @retry="store.retryFailedSend()"
            >
              {{ store.pending.failure.message }}
            </InlineNotice>
            <AppButton variant="ghost" data-test="discard-failed" @click="store.discardFailedSend()">
              {{ ru.chat.discardFailed }}
            </AppButton>
          </div>
        </li>

        <li v-if="store.awaitingAgent" class="feed__item">
          <p class="feed__thinking" role="status" data-test="thinking">
            <span class="feed__dots" aria-hidden="true"><i /><i /><i /></span>
            {{ ru.chat.thinking }}
          </p>
        </li>
      </ol>
    </div>
  </div>
</template>

<style scoped>
/* Positioned so that visually hidden labels inside are clipped by the feed's scroll box;
   otherwise they stretch the page itself and the whole layout scrolls away from the composer. */
.feed {
  position: relative;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
}

.feed__content {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-height: 100%;
  padding: var(--space-3) var(--space-3) var(--space-4);
}

.feed__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.feed__item {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.feed__status,
.feed__thinking {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.feed__thinking {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  width: fit-content;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-lg);
  border-top-left-radius: var(--radius-sm);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
}

.feed__failure {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: var(--space-1);
}

.feed__failure > :first-child {
  align-self: stretch;
}

.feed__dots {
  display: inline-flex;
  gap: var(--space-1);
}

.feed__dots i {
  width: var(--space-2);
  height: var(--space-2);
  border-radius: var(--radius-pill);
  background: var(--color-accent);
  animation: feed-pulse 1.2s ease-in-out infinite;
}

.feed__dots i:nth-child(2) {
  animation-delay: 0.2s;
}

.feed__dots i:nth-child(3) {
  animation-delay: 0.4s;
}

@keyframes feed-pulse {
  0%,
  80%,
  100% {
    opacity: 0.25;
  }

  40% {
    opacity: 1;
  }
}
</style>
