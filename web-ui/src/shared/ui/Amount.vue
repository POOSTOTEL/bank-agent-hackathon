<script setup lang="ts">
import { computed } from 'vue'

import type { Money } from '@/shared/api/types'
import { formatAmount } from '@/shared/format/money'

/** An amount as the bank shows it: large digits, small currency code. */
const props = defineProps<{ value: Money; currency: string }>()

const formatted = computed(() => formatAmount(props.value))
</script>

<template>
  <span class="amount"><span class="amount__value" data-test="amount-value">{{ formatted }}</span><template v-if="currency !== ''">&nbsp;<span class="amount__currency" data-test="amount-currency">{{ currency }}</span></template></span>
</template>

<style scoped>
.amount {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.amount__value {
  font-weight: var(--font-weight-bold);
}

.amount__currency {
  font-size: var(--font-size-currency);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-muted);
  letter-spacing: var(--letter-spacing-caps);
}
</style>
