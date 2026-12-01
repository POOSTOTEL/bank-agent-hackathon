<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, watch } from 'vue'

import { formatAccount } from '@/shared/format/account'
import { formatCountdown } from '@/shared/format/datetime'
import { formatMoney } from '@/shared/format/money'
import { ru } from '@/shared/i18n/ru'
import { useNow } from '@/shared/time/useNow'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { displayedStatus, groupRequisiteSources, statusExplanation } from '../intentView'
import { usePaymentStore } from '../store/paymentStore'

const props = defineProps<{ intentId: string }>()

const store = usePaymentStore()
const now = useNow()

const intent = computed(() => store.intents[props.intentId])
const status = computed(() =>
  intent.value === undefined ? null : displayedStatus(intent.value, now.value),
)
const awaiting = computed(() => status.value === 'AWAITING_CONFIRMATION')
const remainingMs = computed(() =>
  intent.value === undefined ? 0 : Date.parse(intent.value.expiresAt) - now.value,
)
const sourceGroups = computed(() =>
  intent.value === undefined ? [] : groupRequisiteSources(intent.value.requisiteSources),
)
const cancelling = computed(() => store.cancellingIntentId === props.intentId)

onMounted(() => store.startTracking(props.intentId))
onBeforeUnmount(() => store.stopTracking(props.intentId))

// The deadline passed on this screen: the facade learns about it from this request and tells the agent.
watch(status, (current, previous) => {
  if (
    current === 'EXPIRED' &&
    previous === 'AWAITING_CONFIRMATION' &&
    intent.value?.status === 'AWAITING_CONFIRMATION'
  ) {
    void store.refreshIntent(props.intentId)
  }
})
</script>

<template>
  <article
    v-if="intent !== undefined && status !== null"
    class="card"
    :class="`card--${status.toLowerCase()}`"
    :aria-label="ru.payment.cardLabel"
    data-test="payment-card"
  >
    <header class="card__header">
      <h3 class="card__title">{{ ru.payment.cardTitle }}</h3>
      <span class="card__status" data-test="payment-status">{{ ru.payment.status[status] }}</span>
    </header>

    <p class="card__amount" data-test="payment-amount">
      {{ formatMoney(intent.requisites.amount, intent.requisites.currency) }}
    </p>

    <dl class="card__requisites">
      <div class="card__row">
        <dt>{{ ru.payment.field.RECIPIENT_NAME }}</dt>
        <dd data-test="payment-recipient">{{ intent.requisites.recipient.name }}</dd>
      </div>
      <div class="card__row">
        <dt>{{ ru.payment.field.RECIPIENT_UNP }}</dt>
        <dd>{{ intent.requisites.recipient.unp }}</dd>
      </div>
      <div class="card__row">
        <dt>{{ ru.payment.field.RECIPIENT_ACCOUNT }}</dt>
        <dd class="card__account">{{ formatAccount(intent.requisites.recipient.account) }}</dd>
      </div>
      <div class="card__row">
        <dt>{{ ru.payment.recipientBank }}</dt>
        <dd>
          {{ intent.requisites.recipient.bankName }}, {{ ru.payment.bic }}
          {{ intent.requisites.recipient.bankBic }}
        </dd>
      </div>
      <div class="card__row">
        <dt>{{ ru.payment.field.PAYER_ACCOUNT }}</dt>
        <dd class="card__account">{{ formatAccount(intent.requisites.payerAccount) }}</dd>
      </div>
      <div class="card__row">
        <dt>{{ ru.payment.field.PURPOSE }}</dt>
        <dd>{{ intent.requisites.purpose }}</dd>
      </div>
    </dl>

    <section v-if="sourceGroups.length > 0" class="card__sources" data-test="payment-sources">
      <h4 class="card__subtitle">{{ ru.payment.sourcesTitle }}</h4>
      <ul>
        <li v-for="group in sourceGroups" :key="group.description">
          <span class="card__source-fields">
            {{ group.fields.map((field) => ru.payment.field[field]).join(', ') }}:
          </span>
          {{ group.description }}
        </li>
      </ul>
    </section>

    <InlineNotice
      v-for="warning in intent.warnings"
      :key="warning.code"
      tone="warning"
      data-test="payment-warning"
    >
      {{ warning.message }}
      <template v-if="warning.available !== null && warning.required !== null">
        {{ ru.payment.warningAvailable }}
        {{ formatMoney(warning.available, intent.requisites.currency) }},
        {{ ru.payment.warningRequired }}
        {{ formatMoney(warning.required, intent.requisites.currency) }}<template
          v-if="warning.shortfall !== null"
          >, {{ ru.payment.warningShortfall }}
          {{ formatMoney(warning.shortfall, intent.requisites.currency) }}</template
        >.
      </template>
    </InlineNotice>

    <template v-if="awaiting">
      <p class="card__timer" data-test="payment-timer">
        {{ ru.payment.timeLeft }}
        <time role="timer">{{ formatCountdown(remainingMs) }}</time>
      </p>
      <div class="card__actions">
        <AppButton
          variant="primary"
          :disabled="cancelling"
          data-test="payment-confirm"
          @click="store.openOtpDialog(intentId)"
        >
          {{ ru.payment.confirm }}
        </AppButton>
        <AppButton
          variant="danger"
          :busy="cancelling"
          data-test="payment-cancel"
          @click="store.cancelPayment(intentId)"
        >
          {{ ru.payment.cancel }}
        </AppButton>
      </div>
    </template>
    <p v-else class="card__outcome" role="status" data-test="payment-outcome">
      {{ statusExplanation(intent, status) }}
      <template v-if="status === 'CONFIRMED'">
        {{ ru.payment.documentStatusLabel }}
        {{ ru.payment.documentStatus[intent.documentStatus] }}<template
          v-if="intent.bankReference !== null"
          >, {{ ru.payment.bankReference }} {{ intent.bankReference }}</template
        >.
      </template>
    </p>

    <InlineNotice
      v-if="store.intentErrors[intentId] !== undefined"
      retryable
      data-test="payment-error"
      @retry="store.refreshIntent(intentId)"
    >
      {{ store.intentErrors[intentId] }}
    </InlineNotice>
  </article>
</template>

<style scoped>
.card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid var(--color-border-strong);
  border-left: var(--space-1) solid var(--color-accent);
  border-radius: var(--radius-md);
  background: var(--color-surface-raised);
}

.card--confirmed {
  border-left-color: var(--color-success);
}

.card--cancelled,
.card--expired,
.card--failed {
  border-left-color: var(--color-border-strong);
}

.card__header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.card__title {
  font-size: var(--font-size-md);
}

.card__status {
  padding: var(--space-1) var(--space-3);
  border-radius: var(--radius-pill);
  background: var(--color-accent-soft);
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
}

.card--confirmed .card__status {
  background: var(--color-success-soft);
  color: var(--color-success);
}

.card--cancelled .card__status,
.card--expired .card__status,
.card--failed .card__status {
  background: var(--color-surface-muted);
  color: var(--color-text-muted);
}

.card__amount {
  font-size: var(--font-size-xxl);
  font-weight: var(--font-weight-bold);
  line-height: var(--line-height-tight);
}

.card__requisites {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.card__row {
  display: flex;
  flex-direction: column;
}

.card__row dt {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.card__account {
  font-family: var(--font-family-mono);
  font-size: var(--font-size-sm);
}

.card__subtitle {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
  font-weight: var(--font-weight-medium);
}

.card__sources {
  font-size: var(--font-size-sm);
}

.card__source-fields {
  font-weight: var(--font-weight-medium);
}

.card__timer {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.card__timer time {
  font-weight: var(--font-weight-bold);
  color: var(--color-text);
  font-variant-numeric: tabular-nums;
}

.card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.card__actions > * {
  flex: 1 1 9rem;
}

.card__outcome {
  font-weight: var(--font-weight-medium);
}

@media (min-width: 768px) {
  .card__row {
    display: grid;
    grid-template-columns: 11rem 1fr;
    gap: var(--space-3);
  }
}
</style>
