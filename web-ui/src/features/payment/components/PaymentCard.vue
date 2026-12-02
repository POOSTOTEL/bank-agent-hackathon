<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, watch } from 'vue'

import { formatAccount } from '@/shared/format/account'
import { formatCountdown } from '@/shared/format/datetime'
import { formatMoney } from '@/shared/format/money'
import { ru } from '@/shared/i18n/ru'
import { useNow } from '@/shared/time/useNow'
import Amount from '@/shared/ui/Amount.vue'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'
import StatusDot from '@/shared/ui/StatusDot.vue'

import { displayedStatus, groupRequisiteSources, statusExplanation, statusTone } from '../intentView'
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
    :aria-label="ru.payment.cardLabel"
    data-test="payment-card"
  >
    <div class="card__body">
      <header class="card__header">
        <p class="card__status">
          <StatusDot :tone="statusTone(status)" />
          <span data-test="payment-status">{{ ru.payment.status[status] }}</span>
        </p>
        <h3 class="card__title">{{ ru.payment.cardTitle }}</h3>
      </header>

      <p class="card__amount" data-test="payment-amount">
        <Amount :value="intent.requisites.amount" :currency="intent.requisites.currency" />
      </p>

      <dl class="card__requisites">
        <div class="card__row" data-test="payment-row">
          <dt>{{ ru.payment.field.RECIPIENT_NAME }}</dt>
          <dd data-test="payment-recipient">{{ intent.requisites.recipient.name }}</dd>
        </div>
        <div class="card__row" data-test="payment-row">
          <dt>{{ ru.payment.field.RECIPIENT_UNP }}</dt>
          <dd data-test="payment-unp">{{ intent.requisites.recipient.unp }}</dd>
        </div>
        <div class="card__row" data-test="payment-row">
          <dt>{{ ru.payment.field.RECIPIENT_ACCOUNT }}</dt>
          <dd class="card__account" data-test="payment-recipient-account">
            {{ formatAccount(intent.requisites.recipient.account) }}
          </dd>
        </div>
        <div class="card__row" data-test="payment-row">
          <dt>{{ ru.payment.recipientBank }}</dt>
          <dd>
            {{ intent.requisites.recipient.bankName }}, {{ ru.payment.bic }}
            {{ intent.requisites.recipient.bankBic }}
          </dd>
        </div>
        <div class="card__row" data-test="payment-row">
          <dt>{{ ru.payment.field.PURPOSE }}</dt>
          <dd data-test="payment-purpose">{{ intent.requisites.purpose }}</dd>
        </div>
        <div class="card__row" data-test="payment-row">
          <dt>{{ ru.payment.field.PAYER_ACCOUNT }}</dt>
          <dd class="card__account" data-test="payment-payer-account">
            {{ formatAccount(intent.requisites.payerAccount) }}
          </dd>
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

      <p v-if="!awaiting" class="card__outcome" role="status" data-test="payment-outcome">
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
    </div>

    <footer v-if="awaiting" class="card__footer" data-test="payment-actions">
      <p class="card__timer" data-test="payment-timer">
        {{ ru.payment.timeLeft }}
        <time role="timer">{{ formatCountdown(remainingMs) }}</time>
      </p>
      <div class="card__actions">
        <AppButton
          :busy="cancelling"
          data-test="payment-cancel"
          @click="store.cancelPayment(intentId)"
        >
          {{ ru.payment.cancel }}
        </AppButton>
        <AppButton
          variant="primary"
          :disabled="cancelling"
          data-test="payment-confirm"
          @click="store.openOtpDialog(intentId)"
        >
          {{ ru.payment.confirm }}
        </AppButton>
      </div>
    </footer>
  </article>
</template>

<style scoped>
.card {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: var(--color-surface-raised);
  box-shadow: var(--shadow-raised);
}

.card__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4);
}

.card__header {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.card__status {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.card__title {
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
}

.card__amount {
  font-size: var(--font-size-amount);
  line-height: var(--line-height-tight);
}

.card__requisites {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-border);
}

.card__row {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.card__row dt {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.card__row dd {
  font-weight: var(--font-weight-medium);
}

.card__account {
  font-variant-numeric: tabular-nums;
}

.card__subtitle {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
  font-weight: var(--font-weight-medium);
}

.card__sources {
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
  font-size: var(--font-size-xs);
}

.card__source-fields {
  font-weight: var(--font-weight-medium);
}

.card__outcome {
  font-weight: var(--font-weight-medium);
}

.card__footer {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-3) var(--space-4) var(--space-4);
  border-top: 1px solid var(--color-border);
  background: var(--color-surface-muted);
}

.card__timer {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
  text-align: center;
}

.card__timer time {
  font-weight: var(--font-weight-bold);
  color: var(--color-text);
  font-variant-numeric: tabular-nums;
}

.card__actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-2);
}
</style>
