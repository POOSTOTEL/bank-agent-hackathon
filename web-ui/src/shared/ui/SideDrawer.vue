<script setup lang="ts">
import { ref } from 'vue'

import { ru } from '@/shared/i18n/ru'

import { useFocusTrap } from './useFocusTrap'

defineProps<{ title: string; side: 'left' | 'right' }>()
const emit = defineEmits<{ close: [] }>()

const drawer = ref<HTMLElement | null>(null)

useFocusTrap(drawer, () => emit('close'))
</script>

<template>
  <Teleport to="body">
    <div class="drawer-overlay" @mousedown.self="emit('close')">
      <aside
        ref="drawer"
        class="drawer"
        :class="`drawer--${side}`"
        role="dialog"
        aria-modal="true"
        :aria-label="title"
        tabindex="-1"
      >
        <header class="drawer__header">
          <h2 class="drawer__title">{{ title }}</h2>
          <button
            type="button"
            class="drawer__close"
            :aria-label="ru.common.close"
            data-test="drawer-close"
            @click="emit('close')"
          >
            <span aria-hidden="true">&times;</span>
          </button>
        </header>
        <div class="drawer__body">
          <slot />
        </div>
      </aside>
    </div>
  </Teleport>
</template>

<style scoped>
.drawer-overlay {
  position: fixed;
  inset: 0;
  z-index: var(--layer-drawer);
  display: flex;
  background: var(--color-overlay);
}

.drawer {
  display: flex;
  flex-direction: column;
  width: var(--size-drawer);
  height: 100%;
  background: var(--color-surface);
  box-shadow: var(--shadow-overlay);
}

.drawer--right {
  margin-left: auto;
}

.drawer__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-2) var(--space-2) var(--space-2) var(--space-4);
  border-bottom: 1px solid var(--color-border);
}

.drawer__title {
  font-size: var(--font-size-lg);
}

.drawer__close {
  flex: none;
  width: var(--size-touch);
  height: var(--size-touch);
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  font-size: var(--font-size-xl);
  cursor: pointer;
}

.drawer__close:hover {
  background: var(--color-surface-muted);
}

.drawer__body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}
</style>
