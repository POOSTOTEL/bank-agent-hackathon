<script setup lang="ts">
import { computed, ref, useId } from 'vue'

import { ru } from '@/shared/i18n/ru'

import IconClose from './icons/IconClose.vue'
import { useFocusTrap } from './useFocusTrap'

/**
 * A sheet that slides up from the bottom of the module, with a handle on top. Escape, the close
 * button and a tap on the backdrop close it, except a `persistent` sheet, which only its own
 * controls close (for example while a payment code is being checked).
 */
const props = withDefaults(defineProps<{ open: boolean; title: string; persistent?: boolean }>(), {
  persistent: false,
})
const emit = defineEmits<{ close: [] }>()

const sheet = ref<HTMLElement | null>(null)
const titleId = useId()

function requestClose(): void {
  if (!props.persistent) {
    emit('close')
  }
}

useFocusTrap(
  sheet,
  requestClose,
  computed(() => props.open),
)
</script>

<template>
  <Teleport to="body">
    <Transition name="sheet">
      <div
        v-if="open"
        class="sheet-backdrop"
        data-test="sheet-backdrop"
        @mousedown.self="requestClose"
      >
        <section
          ref="sheet"
          class="sheet"
          role="dialog"
          aria-modal="true"
          :aria-labelledby="titleId"
          tabindex="-1"
          data-test="sheet"
        >
          <span class="sheet__handle" aria-hidden="true" data-test="sheet-handle" />
          <header class="sheet__header">
            <h2 :id="titleId" class="sheet__title">{{ title }}</h2>
            <button
              type="button"
              class="sheet__close"
              :aria-label="ru.common.close"
              :disabled="persistent"
              data-test="sheet-close"
              @click="emit('close')"
            >
              <IconClose />
            </button>
          </header>
          <div class="sheet__body">
            <slot />
          </div>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.sheet-backdrop {
  position: fixed;
  inset: 0;
  z-index: var(--layer-sheet);
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  align-items: center;
  background: var(--color-overlay);
}

.sheet {
  display: flex;
  flex-direction: column;
  width: 100%;
  max-width: var(--size-module);
  max-height: var(--size-sheet-max-height);
  border-radius: var(--radius-xl) var(--radius-xl) 0 0;
  background: var(--color-surface);
  box-shadow: var(--shadow-overlay);
  /* The home indicator of a phone must not cover the last control of the sheet. */
  padding-bottom: env(safe-area-inset-bottom);
}

.sheet:focus {
  outline: none;
}

.sheet__handle {
  flex: none;
  align-self: center;
  width: var(--size-handle-width);
  height: var(--size-handle-height);
  margin-top: var(--space-2);
  border-radius: var(--radius-pill);
  background: var(--color-handle);
}

.sheet__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-2) var(--space-2) 0 var(--space-5);
}

.sheet__title {
  font-size: var(--font-size-lg);
  line-height: var(--line-height-tight);
}

.sheet__close {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: var(--size-touch);
  height: var(--size-touch);
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--color-text-muted);
  cursor: pointer;
}

.sheet__close:hover:not(:disabled) {
  background: var(--color-surface-muted);
}

.sheet__close:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.sheet__body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: var(--space-3) var(--space-5) var(--space-5);
}

.sheet-enter-active,
.sheet-leave-active {
  transition: background-color var(--duration-sheet) ease;
}

.sheet-enter-active .sheet,
.sheet-leave-active .sheet {
  transition: transform var(--duration-sheet) ease;
}

.sheet-enter-from,
.sheet-leave-to {
  background-color: transparent;
}

.sheet-enter-from .sheet,
.sheet-leave-to .sheet {
  transform: translateY(100%);
}
</style>
