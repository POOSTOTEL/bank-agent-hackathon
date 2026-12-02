<script lang="ts">
export type StatusTone = 'pending' | 'success' | 'warning' | 'muted' | 'danger'
</script>

<script setup lang="ts">
/** A small coloured dot before a document status, as in the bank's document lists. */
defineProps<{ tone: StatusTone }>()
</script>

<template>
  <span class="status-dot" :class="`status-dot--${tone}`" aria-hidden="true" />
</template>

<style scoped>
.status-dot {
  display: inline-block;
  flex: none;
  width: var(--size-status-dot);
  height: var(--size-status-dot);
  border-radius: var(--radius-pill);
}

.status-dot--pending {
  background: var(--color-status-pending);
}

.status-dot--success {
  background: var(--color-status-success);
}

.status-dot--warning {
  background: var(--color-status-warning);
}

.status-dot--muted {
  background: var(--color-status-muted);
}

.status-dot--danger {
  background: var(--color-status-danger);
}
</style>
