<script setup lang="ts">
import { computed, watch } from 'vue'

import { useChatStore } from '@/features/chat/store/chatStore'
import { formatAccount } from '@/shared/format/account'
import { formatCountdown, formatTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import { useNow } from '@/shared/time/useNow'
import Amount from '@/shared/ui/Amount.vue'
import AppButton from '@/shared/ui/AppButton.vue'
import BottomSheet from '@/shared/ui/BottomSheet.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'
import StatusDot from '@/shared/ui/StatusDot.vue'

import { displayedStatus, groupRequisiteSources, statusExplanation, statusTone } from '../intentView'
import { usePaymentStore } from '../store/paymentStore'

/**
 * The expanded draft: every requisite scrolls, «Отменить платёж» and «Подтвердить» stay pinned at
 * the bottom. It reads the same intent state as the card and the OTP window, so a cancellation
 * through the chat, the deadline or a newer draft turns it into the final status at once.
 */
const store = usePaymentStore()
const chat = useChatStore()
const now = useNow()

const intent = computed(() =>
  store.draftSheetIntentId === null ? undefined : store.intents[store.draftSheetIntentId],
)
const status = computed(() =>
  intent.value === undefined ? null : displayedStatus(intent.value, now.value),
)
const awaiting = computed(() => status.value === 'AWAITING_CONFIRMATION')
const cancelling = computed(
  () => intent.value !== undefined && store.cancellingIntentId === intent.value.intentId,
)
const remainingMs = computed(() =>
  intent.value === undefined ? 0 : Date.parse(intent.value.expiresAt) - now.value,
)
const sourceGroups = computed(() =>
  intent.value === undefined ? [] : groupRequisiteSources(intent.value.requisiteSources),
)

// Only the draft of the chat on screen can be expanded.
watch(
  () => chat.activeChatId,
  (chatId) => {
    if (intent.value !== undefined && intent.value.chatId !== chatId) {
      store.closeDraftSheet()
    }
  },
)

function cancel(): void {
  if (intent.value !== undefined) {
    void store.cancelPayment(intent.value.intentId)
  }
}
</script>

<template>
  <BottomSheet
    :open="intent !== undefined && status !== null"
    :title="ru.payment.draft.title"
    tall
    @close="store.closeDraftSheet()"
  >
    <div v-if="intent !== undefined && status !== null" class="draft" data-test="draft-sheet">
      <p class="draft__status" data-test="draft-sheet-status">
        <StatusDot :tone="statusTone(status)" />
        <span>{{ ru.payment.status[status] }}</span>
      </p>

      <p class="draft__amount" data-test="draft-sheet-amount">
        <Amount :value="intent.requisites.amount" :currency="intent.requisites.currency" />
      </p>

      <p v-if="!awaiting" class="draft__outcome" role="status" data-test="draft-sheet-outcome">
        {{ statusExplanation(intent, status) }}
      </p>

      <dl class="draft__rows">
        <div class="draft__row">
          <dt>{{ ru.payment.field.RECIPIENT_NAME }}</dt>
          <dd>{{ intent.requisites.recipient.name }}</dd>
        </div>
        <div class="draft__row">
          <dt>{{ ru.payment.field.PAYER_ACCOUNT }}</dt>
          <dd class="draft__account">{{ formatAccount(intent.requisites.payerAccount) }}</dd>
        </div>
      </dl>

      <section class="draft__section">
        <h3 class="draft__subtitle">{{ ru.payment.draft.recipientRequisites }}</h3>
        <dl class="draft__rows">
          <div class="draft__row">
            <dt>{{ ru.payment.field.RECIPIENT_UNP }}</dt>
            <dd>{{ intent.requisites.recipient.unp }}</dd>
          </div>
          <div class="draft__row">
            <dt>{{ ru.payment.field.RECIPIENT_ACCOUNT }}</dt>
            <dd class="draft__account">{{ formatAccount(intent.requisites.recipient.account) }}</dd>
          </div>
          <div class="draft__row">
            <dt>{{ ru.payment.recipientBank }}</dt>
            <dd>
              {{ intent.requisites.recipient.bankName }}, {{ ru.payment.bic }}
              {{ intent.requisites.recipient.bankBic }}
            </dd>
          </div>
        </dl>
      </section>

      <dl class="draft__rows">
        <div class="draft__row">
          <dt>{{ ru.payment.field.PURPOSE }}</dt>
          <dd>{{ intent.requisites.purpose }}</dd>
        </div>
      </dl>

      <section v-if="sourceGroups.length > 0" class="draft__sources">
        <h3 class="draft__subtitle">{{ ru.payment.sourcesTitle }}</h3>
        <ul>
          <li v-for="group in sourceGroups" :key="group.description">
            <span class="draft__source-fields">
              {{ group.fields.map((field) => ru.payment.field[field]).join(', ') }}:
            </span>
            {{ group.description }}
          </li>
        </ul>
      </section>

      <p v-if="awaiting" class="draft__deadline" data-test="draft-sheet-deadline">
        {{ ru.payment.draft.deadline }}
        <time :datetime="intent.expiresAt">{{ formatTime(intent.expiresAt) }}</time>
        · {{ ru.payment.timeLeft }}
        <time role="timer">{{ formatCountdown(remainingMs) }}</time>
      </p>

      <InlineNotice
        v-for="warning in intent.warnings"
        :key="warning.code"
        tone="warning"
      >
        {{ warning.message }}
      </InlineNotice>

      <InlineNotice
        v-if="store.intentErrors[intent.intentId] !== undefined"
        retryable
        @retry="store.refreshIntent(intent.intentId)"
      >
        {{ store.intentErrors[intent.intentId] }}
      </InlineNotice>
    </div>

    <template #footer>
      <div class="draft__actions">
        <AppButton
          :busy="cancelling"
          :disabled="!awaiting"
          data-test="draft-sheet-cancel"
          @click="cancel"
        >
          {{ ru.payment.draft.cancel }}
        </AppButton>
        <AppButton
          variant="primary"
          :disabled="!awaiting || cancelling"
          data-test="draft-sheet-confirm"
          @click="store.confirmFromDraftSheet()"
        >
          {{ ru.payment.confirm }}
        </AppButton>
      </div>
    </template>
  </BottomSheet>
</template>

<style scoped>
.draft {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.draft__status {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.draft__amount {
  font-size: var(--font-size-amount);
  line-height: var(--line-height-tight);
}

.draft__outcome {
  font-weight: var(--font-weight-medium);
}

.draft__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-border);
}

.draft__rows {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.draft__row {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.draft__row dt {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.draft__row dd {
  font-weight: var(--font-weight-medium);
}

.draft__account {
  font-variant-numeric: tabular-nums;
}

.draft__subtitle {
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-muted);
}

.draft__sources {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
  font-size: var(--font-size-xs);
}

.draft__source-fields {
  font-weight: var(--font-weight-medium);
}

.draft__deadline {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.draft__deadline time {
  font-weight: var(--font-weight-bold);
  color: var(--color-text);
  font-variant-numeric: tabular-nums;
}

.draft__actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-2);
}
</style>
