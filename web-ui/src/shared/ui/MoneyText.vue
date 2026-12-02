<script setup lang="ts">
import { computed } from 'vue'

import { splitMoneyText } from '@/shared/format/money'

/**
 * Free text with every recognised amount formatted like `Amount` and kept on one line. The text
 * itself is not changed otherwise: УНП, IBAN, dates and identifiers stay exactly as they came.
 */
const props = defineProps<{ text: string }>()

const parts = computed(() => splitMoneyText(props.text))
</script>

<template>
  <template v-for="(part, index) in parts" :key="index"
    ><span v-if="part.money" class="money-text__amount" data-test="money">{{ part.text }}</span
    ><template v-else>{{ part.text }}</template></template
  >
</template>

<style scoped>
/* The global `overflow-wrap: anywhere` would otherwise split the digits of a long amount. */
.money-text__amount {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  overflow-wrap: normal;
}
</style>
