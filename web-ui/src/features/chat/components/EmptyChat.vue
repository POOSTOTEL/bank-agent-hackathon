<script setup lang="ts">
import { ru } from '@/shared/i18n/ru'

const emit = defineEmits<{ pick: [text: string] }>()
</script>

<template>
  <section class="empty" data-test="empty-chat">
    <h2 class="empty__title">{{ ru.chat.emptyTitle }}</h2>
    <p class="empty__hint">{{ ru.chat.emptyHint }}</p>
    <ul class="empty__examples">
      <li v-for="example in ru.chat.examples" :key="example">
        <button type="button" class="empty__example" data-test="example" @click="emit('pick', example)">
          {{ example }}
        </button>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.empty {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  margin: auto 0;
  padding: var(--space-4) 0;
}

.empty__title {
  font-size: var(--font-size-xl);
  line-height: var(--line-height-tight);
}

.empty__hint {
  color: var(--color-text-muted);
}

.empty__examples {
  display: grid;
  gap: var(--space-2);
}

.empty__example {
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  text-align: left;
  cursor: pointer;
}

.empty__example:hover {
  border-color: var(--color-accent);
  background: var(--color-accent-soft);
}

@media (min-width: 768px) {
  .empty__examples {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
