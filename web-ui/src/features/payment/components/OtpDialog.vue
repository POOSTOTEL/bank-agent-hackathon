<script setup lang="ts">
import { computed, nextTick, ref, useId, watch } from 'vue'

import { formatAccount } from '@/shared/format/account'
import { formatCountdown } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import { useNow } from '@/shared/time/useNow'
import Amount from '@/shared/ui/Amount.vue'
import AppButton from '@/shared/ui/AppButton.vue'
import BottomSheet from '@/shared/ui/BottomSheet.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { displayedStatus, statusExplanation } from '../intentView'
import { usePaymentStore } from '../store/paymentStore'

const OTP_LENGTH = 6
const NOT_DIGITS = /\D/g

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
const open = computed(() => intent.value !== undefined && status.value !== null)
const awaiting = computed(() => status.value === 'AWAITING_CONFIRMATION')
const checking = computed(() => store.confirmation.phase === 'checking')
const codeComplete = computed(() => otp.value.length === OTP_LENGTH)
const remainingMs = computed(() =>
  intent.value === undefined ? 0 : Date.parse(intent.value.expiresAt) - now.value,
)

/** Keeps only digits: a code pasted from a message often comes with spaces around it. */
function onCodeInput(event: Event): void {
  const field = event.target as HTMLInputElement
  otp.value = field.value.replace(NOT_DIGITS, '').slice(0, OTP_LENGTH)
  field.value = otp.value
}

/** The only place that sends the confirmation: the click on the button of this window. */
function onConfirmClick(): void {
  void store.confirmPayment(otp.value)
}

watch(
  () => store.otpDialog?.intentId,
  () => {
    otp.value = ''
  },
)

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
  <BottomSheet
    :open="open"
    :title="ru.otp.title"
    :persistent="checking"
    @close="store.closeOtpDialog()"
  >
    <div v-if="intent !== undefined && status !== null" class="otp" data-test="otp-dialog">
      <div class="otp__summary">
        <p class="otp__amount">
          <Amount :value="intent.requisites.amount" :currency="intent.requisites.currency" />
        </p>
        <p class="otp__recipient">{{ intent.requisites.recipient.name }}</p>
        <dl class="otp__details">
          <div>
            <dt>{{ ru.payment.field.RECIPIENT_UNP }}</dt>
            <dd>{{ intent.requisites.recipient.unp }}</dd>
          </div>
          <div>
            <dt>{{ ru.payment.field.RECIPIENT_ACCOUNT }}</dt>
            <dd>{{ formatAccount(intent.requisites.recipient.account) }}</dd>
          </div>
          <div>
            <dt>{{ ru.payment.field.PURPOSE }}</dt>
            <dd>{{ intent.requisites.purpose }}</dd>
          </div>
        </dl>
      </div>

      <!-- No submit control and a prevented submit event: Enter in the field sends nothing. -->
      <form v-if="awaiting" class="otp__form" novalidate @submit.prevent>
        <label class="otp__label" :for="otpInputId">
          {{ ru.otp.codeLabel }}
          <span class="otp__hint">{{ ru.otp.codeHint }}</span>
        </label>
        <input
          :id="otpInputId"
          ref="otpInput"
          :value="otp"
          class="otp__input"
          type="text"
          inputmode="numeric"
          autocomplete="one-time-code"
          :maxlength="OTP_LENGTH"
          :readonly="checking"
          :aria-invalid="store.confirmation.phase === 'invalidCode'"
          :aria-describedby="otpErrorId"
          data-initial-focus
          data-test="otp-input"
          @input="onCodeInput"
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
          </InlineNotice>
        </div>

        <div class="otp__actions">
          <AppButton
            variant="primary"
            :busy="checking"
            :disabled="!codeComplete"
            data-test="otp-submit"
            @click="onConfirmClick"
          >
            {{ ru.otp.submit }}
          </AppButton>
          <AppButton variant="ghost" :disabled="checking" data-test="otp-close" @click="store.closeOtpDialog()">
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
  </BottomSheet>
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
  align-items: center;
  gap: var(--space-1);
  padding: var(--space-4);
  border-radius: var(--radius-lg);
  background: var(--color-surface-muted);
  text-align: center;
}

.otp__amount {
  font-size: var(--font-size-amount);
  line-height: var(--line-height-tight);
}

.otp__recipient {
  font-weight: var(--font-weight-medium);
}

.otp__details {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.otp__details div {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: var(--space-1);
}

.otp__details dt::after {
  content: ':';
}

.otp__label {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  font-weight: var(--font-weight-medium);
}

.otp__hint {
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-regular);
  color: var(--color-text-muted);
}

.otp__input {
  width: 100%;
  min-height: calc(var(--size-touch) + var(--space-3));
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  font-size: var(--font-size-xl);
  font-variant-numeric: tabular-nums;
  font-weight: var(--font-weight-bold);
  letter-spacing: var(--letter-spacing-code);
  text-align: center;
}

.otp__input:focus {
  border-color: var(--color-accent);
}

.otp__input[aria-invalid='true'] {
  border-color: var(--color-danger);
}

.otp__timer,
.otp__checking {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.otp__timer {
  text-align: center;
}

.otp__timer time {
  font-weight: var(--font-weight-bold);
  color: var(--color-text);
  font-variant-numeric: tabular-nums;
}

.otp__actions {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
</style>
