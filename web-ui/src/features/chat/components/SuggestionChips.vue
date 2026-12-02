<script setup lang="ts">
import { ru } from '@/shared/i18n/ru'

defineProps<{ suggestions: string[] }>()
const emit = defineEmits<{ pick: [text: string] }>()
</script>

<template>
  <ul class="chips" :aria-label="ru.chat.suggestionsLabel">
    <li v-for="suggestion in suggestions" :key="suggestion">
      <button type="button" class="chips__chip" data-test="suggestion" @click="emit('pick', suggestion)">
        {{ suggestion }}
      </button>
    </li>
  </ul>
</template>

<style scoped>
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.chips__chip {
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-4);
  border: 1px solid var(--color-chip-border);
  border-radius: var(--radius-pill);
  background: var(--color-chip);
  box-shadow: var(--shadow-raised);
  color: var(--color-accent-text);
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
  line-height: var(--line-height-tight);
  text-align: left;
  cursor: pointer;
  transition: background-color var(--duration-fast);
}

.chips__chip:hover {
  background: var(--color-accent-soft);
}
</style>
