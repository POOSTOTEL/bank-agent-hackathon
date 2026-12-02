<script setup lang="ts">
import { RouterView } from 'vue-router'

import { useVisualViewport } from '@/shared/ui/useVisualViewport'

const viewport = useVisualViewport()
</script>

<template>
  <div class="module" :style="viewport">
    <RouterView />
  </div>
</template>

<style scoped>
/* The module is one phone-width column: full screen on a phone, centred from 768px. It is fixed
   to the visible viewport, so the document never scrolls and the composer stays above the keyboard. */
.module {
  position: fixed;
  top: var(--viewport-offset-top, 0);
  right: 0;
  left: 0;
  display: flex;
  flex-direction: column;
  width: 100%;
  max-width: var(--size-module);
  height: var(--viewport-height, 100dvh);
  margin: 0 auto;
}

@media (min-width: 768px) {
  .module {
    border-inline: 1px solid var(--color-border);
    box-shadow: var(--shadow-raised);
  }
}
</style>
