<script setup lang="ts">
import { ru } from '@/shared/i18n/ru'

defineProps<{ text: string; voice: boolean; time: string | null }>()
</script>

<template>
  <article class="user" data-test="user-message">
    <span class="visually-hidden">{{ ru.chat.authorUser }}</span>
    <p class="user__text">{{ text }}</p>
    <p class="user__meta">
      <span v-if="voice">{{ ru.chat.voiceBadge }}</span>
      <time v-if="time !== null">{{ time }}</time>
    </p>
  </article>
</template>

<style scoped>
.user {
  max-width: 85%;
  margin-left: auto;
  padding: var(--space-2) var(--space-4);
  border-radius: var(--radius-lg);
  border-bottom-right-radius: var(--radius-sm);
  background: var(--color-user-bubble);
  box-shadow: var(--shadow-raised);
  color: var(--color-user-bubble-text);
}

.user__text {
  white-space: pre-wrap;
}

.user__meta {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
  font-size: var(--font-size-xs);
  opacity: 0.85;
}
</style>
