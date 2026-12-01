<script setup lang="ts">
import type { SourceRef } from '@/shared/api/types'
import { describeSource } from '@/shared/format/source'
import { ru } from '@/shared/i18n/ru'

defineProps<{ sources: SourceRef[] }>()
</script>

<template>
  <ul v-if="sources.length > 0" class="sources" :aria-label="ru.sources.label">
    <li v-for="(source, index) in sources" :key="index" class="sources__item" data-test="source">
      {{ describeSource(source) }}
    </li>
  </ul>
</template>

<style scoped>
.sources {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  margin-top: var(--space-1);
}

.sources__item {
  padding-left: var(--space-3);
  border-left: 2px solid var(--color-border-strong);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}
</style>
