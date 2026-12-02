<script setup lang="ts">
import { computed } from 'vue'

import PaymentCard from '@/features/payment/components/PaymentCard.vue'
import type { ChatMessage } from '@/shared/api/types'
import { formatTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import InlineNotice from '@/shared/ui/InlineNotice.vue'
import MoneyText from '@/shared/ui/MoneyText.vue'

import AnswerBasis from './AnswerBasis.vue'
import TurnSteps from './TurnSteps.vue'

const props = defineProps<{
  message: ChatMessage
  /** A failed turn can be repeated only while nothing follows it in the feed. */
  retryAllowed: boolean
}>()
const emit = defineEmits<{ retry: [] }>()

const paymentIntentIds = computed(() =>
  props.message.actions
    .filter((action) => action.type === 'SHOW_PAYMENT_CONFIRMATION')
    .map((action) => action.paymentIntent.intentId),
)
const failureText = computed(() =>
  props.message.status === 'FAILED'
    ? (props.message.error?.message ?? ru.chat.turnFailed)
    : null,
)
const author = computed(() =>
  props.message.role === 'SYSTEM_EVENT' ? ru.chat.authorEvent : ru.chat.authorAgent,
)
</script>

<template>
  <article
    class="agent"
    :class="{ 'agent--event': message.role === 'SYSTEM_EVENT' }"
    data-test="agent-message"
  >
    <header class="agent__meta">
      <span class="agent__author">{{ author }}</span>
      <time :datetime="message.createdAt">{{ formatTime(message.createdAt) }}</time>
      <span v-if="message.modelProfile !== null" class="agent__profile">
        {{ ru.chat.modelProfile }} {{ message.modelProfile }}
      </span>
    </header>

    <p v-if="message.text !== ''" class="agent__text" data-test="agent-text"><MoneyText :text="message.text" /></p>

    <InlineNotice
      v-if="failureText !== null"
      :retryable="retryAllowed && message.error?.retryable === true"
      data-test="agent-failure"
      @retry="emit('retry')"
    >
      {{ failureText }}
    </InlineNotice>

    <InlineNotice v-if="message.status === 'INCOMPLETE'" tone="warning" data-test="agent-incomplete">
      {{ ru.chat.turnIncomplete }}
    </InlineNotice>

    <section
      v-if="message.status === 'NEEDS_CLARIFICATION' && message.missing.length > 0"
      class="agent__clarification"
      data-test="clarification"
    >
      <h4 class="agent__subtitle">{{ ru.chat.clarificationTitle }}</h4>
      <ul class="agent__missing">
        <li v-for="item in message.missing" :key="item">{{ item }}</li>
      </ul>
      <p v-if="message.clarificationReason !== null" class="agent__reason">
        {{ ru.chat.clarificationReason }} <MoneyText :text="message.clarificationReason" />
      </p>
    </section>

    <PaymentCard v-for="intentId in paymentIntentIds" :key="intentId" :intent-id="intentId" />

    <AnswerBasis :facts="message.facts" :assumptions="message.assumptions" :gaps="message.gaps" />

    <TurnSteps :steps="message.steps" />
  </article>
</template>

<style scoped>
.agent {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  max-width: 100%;
  padding: var(--space-3) var(--space-4) var(--space-4);
  border-radius: var(--radius-lg);
  border-top-left-radius: var(--radius-sm);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
}

.agent--event {
  background: var(--color-info-soft);
  box-shadow: none;
}

.agent__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.agent__author {
  font-weight: var(--font-weight-bold);
  color: var(--color-accent-text);
}

.agent__text {
  white-space: pre-wrap;
}

.agent__clarification {
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--color-info-soft);
  font-size: var(--font-size-sm);
}

.agent__subtitle {
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-bold);
}

.agent__missing {
  padding-left: var(--space-5);
  list-style: disc;
}

.agent__reason {
  margin-top: var(--space-1);
  color: var(--color-text-muted);
}
</style>
