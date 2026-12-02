<script lang="ts">
export type OverviewView = 'balances' | 'payments'
</script>

<script setup lang="ts">
import { onMounted } from 'vue'

import type { Payment, PaymentStatus } from '@/shared/api/types'
import { formatAccount } from '@/shared/format/account'
import { formatCalendarDate } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import Amount from '@/shared/ui/Amount.vue'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'
import StatusDot, { type StatusTone } from '@/shared/ui/StatusDot.vue'

import { useOverviewStore } from '../store/overviewStore'

defineProps<{ view: OverviewView }>()

const store = useOverviewStore()

onMounted(() => {
  if (store.overview === null) {
    void store.load()
  }
})

function paymentStatus(payment: Payment): string {
  return payment.statusDescription ?? ru.payment.documentStatus[payment.status]
}

function paymentTone(status: PaymentStatus): StatusTone {
  switch (status) {
    case 'ACCEPTED':
    case 'EXECUTED':
      return 'success'
    case 'REJECTED':
      return 'danger'
    case 'UNKNOWN':
      return 'muted'
    case 'DRAFT':
    case 'READY_TO_SIGN':
    case 'AWAITING_SECOND_SIGNATURE':
      return 'pending'
  }
}
</script>

<template>
  <div class="overview" data-test="overview">
    <InlineNotice v-if="store.error !== null" retryable @retry="store.load()">
      {{ store.error }}
    </InlineNotice>
    <p v-else-if="store.overview === null" class="overview__muted" role="status">
      {{ ru.common.loading }}
    </p>

    <template v-if="store.overview !== null">
      <InlineNotice
        v-for="section in store.overview.unavailableSections"
        :key="section.section"
        tone="warning"
      >
        {{ ru.overview.section[section.section] }}: {{ section.message }}
      </InlineNotice>

      <section v-if="view === 'balances'" class="overview__section" :aria-label="ru.overview.balances">
        <div v-if="store.overview.totals.length > 0" class="overview__totals">
          <p class="overview__caption">{{ ru.overview.total }}</p>
          <p v-for="total in store.overview.totals" :key="total.currency" class="overview__total">
            <Amount :value="total.amount" :currency="total.currency" />
          </p>
        </div>
        <p
          v-if="
            store.overview.balances.length === 0 && store.overview.unavailableAccounts.length === 0
          "
          class="overview__muted"
        >
          {{ ru.overview.noAccounts }}
        </p>
        <ul class="overview__list">
          <li
            v-for="balance in store.overview.balances"
            :key="balance.account"
            class="overview__item"
            data-test="overview-balance"
          >
            <span class="overview__amount">
              <Amount :value="balance.balance" :currency="balance.currency" />
            </span>
            <span class="overview__account">{{ formatAccount(balance.account) }}</span>
          </li>
          <li
            v-for="account in store.overview.unavailableAccounts"
            :key="account.account"
            class="overview__item"
          >
            <span class="overview__unavailable">{{ account.message }}</span>
            <span class="overview__account">{{ formatAccount(account.account) }}</span>
          </li>
        </ul>
      </section>

      <section v-else class="overview__section" :aria-label="ru.overview.recentPayments">
        <p v-if="store.overview.recentPayments.length === 0" class="overview__muted">
          {{ ru.overview.noPayments }}
        </p>
        <ul class="overview__list">
          <li
            v-for="payment in store.overview.recentPayments"
            :key="payment.documentId"
            class="overview__item"
            data-test="overview-payment"
          >
            <span class="overview__status">
              <StatusDot :tone="paymentTone(payment.status)" />
              {{ paymentStatus(payment) }}
              <template v-if="payment.documentDate !== null">
                · {{ formatCalendarDate(payment.documentDate) }}
              </template>
            </span>
            <span class="overview__amount">
              <Amount
                v-if="payment.amount !== null"
                :value="payment.amount"
                :currency="payment.currency ?? ''"
              />
              <template v-else>{{ ru.overview.amountMissing }}</template>
            </span>
            <span class="overview__recipient">
              {{ payment.recipientName ?? ru.overview.recipientMissing }}
            </span>
            <span v-if="payment.purpose !== null" class="overview__muted">
              {{ payment.purpose }}
            </span>
          </li>
        </ul>
      </section>
    </template>

    <AppButton variant="ghost" :busy="store.loading" @click="store.load()">
      {{ ru.overview.refresh }}
    </AppButton>
  </div>
</template>

<style scoped>
.overview {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.overview__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.overview__totals {
  padding: var(--space-4);
  border-radius: var(--radius-lg);
  background: var(--gradient-accent);
  color: var(--color-user-bubble-text);
}

.overview__totals :deep(.amount__currency) {
  color: inherit;
  opacity: 0.8;
}

.overview__caption {
  font-size: var(--font-size-sm);
  opacity: 0.9;
}

.overview__total {
  font-size: var(--font-size-xl);
  line-height: var(--line-height-tight);
}

.overview__muted {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.overview__list {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-radius: var(--radius-lg);
  background: var(--color-surface-muted);
}

.overview__item {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  padding: var(--space-3) var(--space-4);
}

.overview__item + .overview__item {
  border-top: 1px solid var(--color-border);
}

.overview__amount {
  font-size: var(--font-size-lg);
  line-height: var(--line-height-tight);
}

.overview__account {
  font-size: var(--font-size-xs);
  font-variant-numeric: tabular-nums;
  color: var(--color-text-muted);
}

.overview__status {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.overview__recipient {
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
}

.overview__unavailable {
  font-size: var(--font-size-sm);
  color: var(--color-warning);
}
</style>
