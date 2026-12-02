<script setup lang="ts">
import { ru } from '@/shared/i18n/ru'
import IconSpark from '@/shared/ui/icons/IconSpark.vue'

import SuggestionChips from './SuggestionChips.vue'

const emit = defineEmits<{ pick: [text: string] }>()
</script>

<template>
  <section class="empty" data-test="empty-chat">
    <div class="empty__greeting">
      <span class="empty__badge" aria-hidden="true"><IconSpark /></span>
      <h2 class="empty__title">{{ ru.chat.emptyTitle }}</h2>
      <p class="empty__hint">{{ ru.chat.emptyHint }}</p>
    </div>
    <SuggestionChips :suggestions="ru.chat.suggestions" @pick="emit('pick', $event)" />
  </section>
</template>

<style scoped>
.empty {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
  margin-top: auto;
  padding: var(--space-4) 0 var(--space-2);
}

.empty__greeting {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-5) var(--space-4);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
}

.empty__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: var(--size-touch);
  height: var(--size-touch);
  margin-bottom: var(--space-1);
  border-radius: var(--radius-md);
  background: var(--gradient-accent);
  color: var(--color-user-bubble-text);
}

.empty__title {
  font-size: var(--font-size-xl);
  line-height: var(--line-height-tight);
}

.empty__hint {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}
</style>
