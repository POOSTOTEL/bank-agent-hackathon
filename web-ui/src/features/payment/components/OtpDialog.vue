<script setup lang="ts">
import { computed, nextTick, ref, useId, watch } from 'vue'

import { formatAccount } from '@/shared/format/account'
import { formatCountdown } from '@/shared/format/datetime'
import { formatMoney } from '@/shared/format/money'
import { ru } from '@/shared/i18n/ru'
import { useNow } from '@/shared/time/useNow'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'
import ModalDialog from '@/shared/ui/ModalDialog.vue'

import { displayedStatus, statusExplanation } from '../intentView'
import { usePaymentStore } from '../store/paymentStore'

const store = usePaymentStore()
const now = useNow()
const otp = ref('')
const otpInput = ref<HTMLInputElement | null>(null)
const closeButton = ref<InstanceType<typeof AppButton> | null>(null)
const otpInputId = useId()
const otpErrorId = useId()

const intent = computed(() =>
  store.otpDialog === null ? undefined : store.intents[store.otpDialog.intentId],
)
const status = computed(() =>
  intent.value === undefined ? null : displayedStatus(intent.value, now.value),
)
const awaiting = computed(() => status.value === 'AWAITING_CONFIRMATION')
const checking = computed(() => store.confirmation.phase === 'checking')
const remainingMs = computed(() =>
  intent.value === undefined ? 0 : Date.parse(intent.value.expiresAt) - now.value,
)
const attemptsLeft = computed(() => store.confirmation.attemptsLeft)

/** The only place that sends the confirmation: the click on the button of this window. */
function onConfirmClick(): void {
  void store.confirmPayment(otp.value.trim())
}

watch(
  () => store.confirmation.phase,
  async (phase) => {
    if (phase === 'invalidCode') {
      otp.value = ''
      await nextTick()
      otpInput.value?.focus()
    }
  },
)

// The entry field disappears with the final state; focus moves to the only remaining control.
watch(awaiting, async (stillAwaiting) => {
  if (!stillAwaiting) {
    await nextTick()
    const element: unknown = closeButton.value?.$el
    if (element instanceof HTMLElement) {
      element.focus()
    }
  }
})
</script>

<template>
  <ModalDialog
    v-if="intent !== undefined && status !== null"
    :title="ru.otp.title"
    @close="store.closeOtpDialog()"
  >
    <div class="otp" data-test="otp-dialog">
      <dl class="otp__summary">
        <div>
          <dt>{{ ru.payment.field.AMOUNT }}</dt>
          <dd class="otp__amount">
            {{ formatMoney(intent.requisites.amount, intent.requisites.currency) }}
          </dd>
        </div>
        <div>
          <dt>{{ ru.payment.field.RECIPIENT_NAME }}</dt>
          <dd>
            {{ intent.requisites.recipient.name }}, {{ ru.payment.field.RECIPIENT_UNP }}
            {{ intent.requisites.recipient.unp }}
          </dd>
        </div>
        <div>
          <dt>{{ ru.payment.field.RECIPIENT_ACCOUNT }}</dt>
          <dd class="otp__account">{{ formatAccount(intent.requisites.recipient.account) }}</dd>
        </div>
        <div>
          <dt>{{ ru.payment.field.PURPOSE }}</dt>
          <dd>{{ intent.requisites.purpose }}</dd>
        </div>
      </dl>

      <!-- No submit control and a prevented submit event: Enter in the field sends nothing. -->
      <form v-if="awaiting" class="otp__form" novalidate @submit.prevent>
        <label class="otp__label" :for="otpInputId">{{ ru.otp.codeLabel }}</label>
        <input
          :id="otpInputId"
          ref="otpInput"
          v-model="otp"
          class="otp__input"
          type="text"
          inputmode="numeric"
          autocomplete="one-time-code"
          maxlength="12"
          :readonly="checking"
          :aria-invalid="store.confirmation.phase === 'invalidCode'"
          :aria-describedby="otpErrorId"
          data-initial-focus
          data-test="otp-input"
        />
        <p class="otp__timer">
          {{ ru.payment.timeLeft }} <time role="timer">{{ formatCountdown(remainingMs) }}</time>
        </p>

        <div :id="otpErrorId" class="otp__feedback" aria-live="assertive">
          <p v-if="checking" class="otp__checking" data-test="otp-checking">
            {{ ru.otp.checking }}
          </p>
          <InlineNotice
            v-else-if="store.confirmation.message !== null"
            data-test="otp-error"
          >
            {{ store.confirmation.message }}
            <template v-if="attemptsLeft !== null">
              {{ ru.otp.attemptsLeft(attemptsLeft) }}
            </template>
          </InlineNotice>
        </div>

        <div class="otp__actions">
          <AppButton
            variant="primary"
            :busy="checking"
            :disabled="otp.trim() === ''"
            data-test="otp-submit"
            @click="onConfirmClick"
          >
            {{ ru.otp.submit }}
          </AppButton>
          <AppButton data-test="otp-close" @click="store.closeOtpDialog()">
            {{ ru.common.close }}
          </AppButton>
        </div>
      </form>

      <div v-else class="otp__outcome">
        <InlineNotice
          :tone="status === 'CONFIRMED' ? 'success' : 'warning'"
          data-test="otp-outcome"
        >
          {{ statusExplanation(intent, status) }}
          <template v-if="status === 'CONFIRMED' && intent.bankReference !== null">
            {{ ru.otp.bankReference }} {{ intent.bankReference }}.
          </template>
        </InlineNotice>
        <AppButton
          ref="closeButton"
          variant="primary"
          data-test="otp-close"
          @click="store.closeOtpDialog()"
        >
          {{ ru.common.close }}
        </AppButton>
      </div>
    </div>
  </ModalDialog>
</template>

<style scoped>
.otp,
.otp__form,
.otp__outcome {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.otp__summary {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
  font-size: var(--font-size-sm);
}

.otp__summary dt {
  color: var(--color-text-muted);
}

.otp__amount {
  font-size: var(--font-size-lg);
  font-weight: var(--font-weight-bold);
}

.otp__account {
  font-family: var(--font-family-mono);
}

.otp__label {
  font-weight: var(--font-weight-medium);
}

.otp__input {
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  font-size: var(--font-size-lg);
  letter-spacing: 0.2em;
}

.otp__input[aria-invalid='true'] {
  border-color: var(--color-danger);
}

.otp__timer,
.otp__checking {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.otp__timer time {
  font-weight: var(--font-weight-bold);
  color: var(--color-text);
  font-variant-numeric: tabular-nums;
}

.otp__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.otp__actions > * {
  flex: 1 1 9rem;
}
</style>
