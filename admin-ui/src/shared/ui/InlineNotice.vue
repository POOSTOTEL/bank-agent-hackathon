<script setup lang="ts">
import { ru } from '@/shared/i18n/ru'

import AppButton from './AppButton.vue'

withDefaults(
  defineProps<{
    tone?: 'error' | 'warning' | 'info' | 'success'
    retryable?: boolean
    retryLabel?: string
  }>(),
  { tone: 'error', retryable: false, retryLabel: ru.common.retry },
)
const emit = defineEmits<{ retry: [] }>()
</script>

<template>
  <div class="notice" :class="`notice--${tone}`" :role="tone === 'error' ? 'alert' : 'status'">
    <p class="notice__text"><slot /></p>
    <AppButton v-if="retryable" data-test="notice-retry" @click="emit('retry')">
      {{ retryLabel }}
    </AppButton>
  </div>
</template>

<style scoped>
.notice {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  font-size: var(--font-size-sm);
}

.notice__text {
  flex: 1 1 12rem;
}

.notice--error {
  background: var(--color-danger-soft);
  color: var(--color-danger);
}

.notice--warning {
  background: var(--color-warning-soft);
  color: var(--color-warning);
}

.notice--info {
  background: var(--color-info-soft);
  color: var(--color-text);
}

.notice--success {
  background: var(--color-success-soft);
  color: var(--color-success);
}
</style>
