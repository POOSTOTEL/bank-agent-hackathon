<script setup lang="ts">
import { ref, useId } from 'vue'

import { ru } from '@/shared/i18n/ru'

import { useFocusTrap } from './useFocusTrap'

defineProps<{ title: string }>()
const emit = defineEmits<{ close: [] }>()

const dialog = ref<HTMLElement | null>(null)
const titleId = useId()

useFocusTrap(dialog, () => emit('close'))
</script>

<template>
  <Teleport to="body">
    <div class="modal-overlay" @mousedown.self="emit('close')">
      <section
        ref="dialog"
        class="modal"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="titleId"
        tabindex="-1"
      >
        <header class="modal__header">
          <h2 :id="titleId" class="modal__title">{{ title }}</h2>
          <button
            type="button"
            class="modal__close"
            :aria-label="ru.common.close"
            data-test="modal-close"
            @click="emit('close')"
          >
            <span aria-hidden="true">&times;</span>
          </button>
        </header>
        <div class="modal__body">
          <slot />
        </div>
      </section>
    </div>
  </Teleport>
</template>

<style scoped>
.modal-overlay {
  position: fixed;
  inset: 0;
  z-index: var(--layer-modal);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-4);
  background: var(--color-overlay);
  overflow-y: auto;
}

.modal {
  width: var(--size-dialog);
  max-height: 100%;
  overflow-y: auto;
  background: var(--color-surface-raised);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-overlay);
}

.modal__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-3) 0 var(--space-5);
}

.modal__title {
  font-size: var(--font-size-lg);
  line-height: var(--line-height-tight);
}

.modal__close {
  flex: none;
  width: var(--size-touch);
  height: var(--size-touch);
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  font-size: var(--font-size-xl);
  cursor: pointer;
}

.modal__close:hover {
  background: var(--color-surface-muted);
}

.modal__body {
  padding: var(--space-3) var(--space-5) var(--space-5);
}
</style>
