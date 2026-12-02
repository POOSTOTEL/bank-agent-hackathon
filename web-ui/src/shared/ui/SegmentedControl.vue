<script setup lang="ts" generic="T extends string">
/** A pill switch between a few views of the same content, as in the bank's lists. */
defineProps<{ options: { value: T; label: string }[]; label: string }>()
const model = defineModel<T>({ required: true })
</script>

<template>
  <div class="segmented" role="group" :aria-label="label">
    <button
      v-for="option in options"
      :key="option.value"
      type="button"
      class="segmented__option"
      :aria-pressed="model === option.value"
      data-test="segment"
      @click="model = option.value"
    >
      {{ option.label }}
    </button>
  </div>
</template>

<style scoped>
.segmented {
  display: flex;
  gap: var(--space-1);
  padding: var(--space-1);
  border-radius: var(--radius-md);
  background: var(--color-segment-track);
}

.segmented__option {
  flex: 1;
  min-height: calc(var(--size-touch) - 2 * var(--space-1));
  padding: var(--space-1) var(--space-3);
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text-muted);
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-medium);
  cursor: pointer;
  transition: background-color var(--duration-fast);
}

.segmented__option[aria-pressed='true'] {
  background: var(--color-segment-thumb);
  box-shadow: var(--shadow-segment);
  color: var(--color-text);
}
</style>
