<script setup lang="ts">
import { computed } from 'vue'

import { useChatStore } from '@/features/chat/store/chatStore'
import { ru } from '@/shared/i18n/ru'
import { useNow } from '@/shared/time/useNow'
import Amount from '@/shared/ui/Amount.vue'
import { verticalSwipe } from '@/shared/ui/verticalSwipe'

import { usePaymentStore } from '../store/paymentStore'

/**
 * The draft of the current chat that still waits for confirmation, pinned above the message
 * field. A tap, the button or a swipe up expands it into the draft sheet.
 */
const store = usePaymentStore()
const chat = useChatStore()
const now = useNow()

const draft = computed(() => store.draftFor(chat.activeChatId, now.value))
const expanded = computed(
  () => draft.value !== null && store.draftSheetIntentId === draft.value.intentId,
)

function open(): void {
  if (draft.value !== null) {
    store.openDraftSheet(draft.value.intentId)
  }
}

const swipe = verticalSwipe((direction) => {
  if (direction === 'up') {
    open()
  }
})
</script>

<template>
  <div
    v-if="draft !== null"
    class="draft-bar"
    data-test="draft-bar"
    @click="open"
    @touchstart.passive="swipe.onTouchstart"
    @touchend="swipe.onTouchend"
  >
    <span class="draft-bar__handle" aria-hidden="true" />
    <div class="draft-bar__content">
      <div class="draft-bar__text">
        <p class="draft-bar__title" data-test="draft-bar-title">{{ ru.payment.draft.title }}</p>
        <p class="draft-bar__recipient" data-test="draft-bar-recipient">
          {{ draft.requisites.recipient.name }}
        </p>
      </div>
      <p class="draft-bar__amount" data-test="draft-bar-amount">
        <Amount :value="draft.requisites.amount" :currency="draft.requisites.currency" />
      </p>
      <button
        type="button"
        class="draft-bar__open"
        aria-haspopup="dialog"
        :aria-expanded="expanded"
        :aria-label="ru.payment.draft.openLabel"
        data-test="draft-bar-open"
        @click.stop="open"
      >
        {{ ru.payment.draft.open }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.draft-bar {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  padding: var(--space-1) var(--space-3) var(--space-2);
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
  cursor: pointer;
  touch-action: none;
}

.draft-bar__handle {
  align-self: center;
  width: var(--size-handle-width);
  height: var(--size-handle-height);
  border-radius: var(--radius-pill);
  background: var(--color-handle);
}

.draft-bar__content {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: var(--color-surface-muted);
}

.draft-bar__text {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.draft-bar__title {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.draft-bar__recipient {
  overflow: hidden;
  font-weight: var(--font-weight-medium);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.draft-bar__amount {
  flex: none;
  font-weight: var(--font-weight-bold);
  white-space: nowrap;
}

.draft-bar__open {
  flex: none;
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-4);
  border: 0;
  border-radius: var(--radius-pill);
  background: var(--gradient-accent);
  color: var(--color-text-on-accent);
  font-weight: var(--font-weight-medium);
  cursor: pointer;
}
</style>
