<script setup lang="ts">
import { shortClientName } from '@/shared/format/clientName'
import { ru } from '@/shared/i18n/ru'
import IconAccounts from '@/shared/ui/icons/IconAccounts.vue'
import IconBack from '@/shared/ui/icons/IconBack.vue'
import IconHistory from '@/shared/ui/icons/IconHistory.vue'
import IconNewChat from '@/shared/ui/icons/IconNewChat.vue'

defineProps<{ clientName: string | null; newChatDisabled: boolean }>()
const emit = defineEmits<{ close: []; openAccounts: []; openHistory: []; newChat: [] }>()

/** The single exit from the module: the back arrow of the header. */
function leaveModule(): void {
  emit('close')
}
</script>

<template>
  <header class="module-header">
    <button
      type="button"
      class="module-header__button"
      :aria-label="ru.module.close"
      :title="ru.module.close"
      data-test="module-close"
      @click="leaveModule"
    >
      <IconBack />
    </button>

    <div class="module-header__heading">
      <h1 class="module-header__title">{{ ru.module.title }}</h1>
      <p v-if="clientName !== null" class="module-header__client" data-test="client-name">
        {{ shortClientName(clientName) }}
      </p>
    </div>

    <button
      type="button"
      class="module-header__button"
      :aria-label="ru.module.openAccounts"
      :title="ru.module.openAccounts"
      data-test="open-accounts"
      @click="emit('openAccounts')"
    >
      <IconAccounts />
    </button>
    <button
      type="button"
      class="module-header__button"
      :aria-label="ru.module.openHistory"
      :title="ru.module.openHistory"
      data-test="open-history"
      @click="emit('openHistory')"
    >
      <IconHistory />
    </button>
    <button
      type="button"
      class="module-header__button"
      :aria-label="ru.chat.newChat"
      :title="ru.chat.newChat"
      :disabled="newChatDisabled"
      data-test="new-chat"
      @click="emit('newChat')"
    >
      <IconNewChat />
    </button>
  </header>
</template>

<style scoped>
.module-header {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  min-height: var(--size-header);
  padding: var(--space-1) var(--space-2);
  /* In a browser without the bank's app around it the status bar of the phone can overlap. */
  padding-top: max(var(--space-1), env(safe-area-inset-top));
}

.module-header__heading {
  flex: 1;
  min-width: 0;
  text-align: center;
}

.module-header__title {
  font-size: var(--font-size-lg);
  font-weight: var(--font-weight-bold);
  line-height: var(--line-height-tight);
}

.module-header__client {
  overflow: hidden;
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.module-header__button {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: var(--size-touch);
  height: var(--size-touch);
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--color-text);
  cursor: pointer;
  transition: background-color var(--duration-fast);
}

.module-header__button:hover:not(:disabled) {
  background: var(--color-surface-muted);
}

.module-header__button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
</style>
