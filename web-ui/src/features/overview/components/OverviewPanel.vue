<script setup lang="ts">
import { onMounted } from 'vue'

import type { Payment } from '@/shared/api/types'
import { formatAccount } from '@/shared/format/account'
import { formatCalendarDate } from '@/shared/format/datetime'
import { formatMoney } from '@/shared/format/money'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { useOverviewStore } from '../store/overviewStore'

const store = useOverviewStore()

onMounted(() => {
  if (store.overview === null) {
    void store.load()
  }
})

function paymentStatus(payment: Payment): string {
  return payment.statusDescription ?? ru.payment.documentStatus[payment.status]
}
</script>

<template>
  <div class="overview" data-test="overview">
    <div class="overview__toolbar">
      <AppButton variant="ghost" :busy="store.loading" @click="store.load()">
        {{ ru.overview.refresh }}
      </AppButton>
    </div>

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

      <section class="overview__section" :aria-label="ru.overview.balances">
        <h3 class="overview__title">{{ ru.overview.balances }}</h3>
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
            <span class="overview__account">{{ formatAccount(balance.account) }}</span>
            <span class="overview__amount">
              {{ formatMoney(balance.balance, balance.currency) }}
            </span>
          </li>
          <li
            v-for="account in store.overview.unavailableAccounts"
            :key="account.account"
            class="overview__item"
          >
            <span class="overview__account">{{ formatAccount(account.account) }}</span>
            <span class="overview__unavailable">{{ account.message }}</span>
          </li>
        </ul>
        <p v-for="total in store.overview.totals" :key="total.currency" class="overview__total">
          {{ ru.overview.total }}
          <strong>{{ formatMoney(total.amount, total.currency) }}</strong>
        </p>
      </section>

      <section class="overview__section" :aria-label="ru.overview.recentPayments">
        <h3 class="overview__title">{{ ru.overview.recentPayments }}</h3>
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
            <span class="overview__payment-head">
              <span>{{ payment.recipientName ?? ru.overview.recipientMissing }}</span>
              <span class="overview__amount">
                {{
                  payment.amount === null
                    ? ru.overview.amountMissing
                    : formatMoney(payment.amount, payment.currency)
                }}
              </span>
            </span>
            <span class="overview__payment-meta">
              <template v-if="payment.documentDate !== null">
                {{ formatCalendarDate(payment.documentDate) }} ·
              </template>
              {{ paymentStatus(payment) }}
            </span>
            <span v-if="payment.purpose !== null" class="overview__payment-meta">
              {{ payment.purpose }}
            </span>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped>
.overview {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-4);
}

.overview__toolbar {
  display: flex;
  justify-content: flex-end;
}

.overview__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.overview__title {
  font-size: var(--font-size-md);
}

.overview__muted,
.overview__payment-meta {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.overview__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.overview__item {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.overview__account {
  font-family: var(--font-family-mono);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.overview__amount {
  font-weight: var(--font-weight-bold);
  white-space: nowrap;
}

.overview__unavailable {
  font-size: var(--font-size-sm);
  color: var(--color-warning);
}

.overview__total {
  font-size: var(--font-size-sm);
}

.overview__payment-head {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: var(--space-2);
}
</style>
