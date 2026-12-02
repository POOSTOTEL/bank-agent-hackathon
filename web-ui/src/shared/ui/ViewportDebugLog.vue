<script setup lang="ts">
import { computed } from 'vue'

import type { ViewportSample } from './useVisualViewport'
import { formatSample } from './viewportDebug'

/** Latest viewport samples over the page; it never takes taps, so the module stays usable. */
const props = defineProps<{ samples: ViewportSample[] }>()

const VISIBLE_LINES = 12

const lines = computed(() => props.samples.slice(-VISIBLE_LINES).map(formatSample))
</script>

<template>
  <pre class="viewport-log" aria-hidden="true" data-test="viewport-log">{{ lines.join('\n') }}</pre>
</template>

<style scoped>
.viewport-log {
  position: fixed;
  top: var(--safe-area-top);
  right: 0;
  left: 0;
  z-index: 1000;
  margin: 0;
  padding: var(--space-1);
  background: rgb(0 0 0 / 70%);
  color: #fff;
  font-family: var(--font-family-mono);
  font-size: 10px;
  line-height: 1.3;
  white-space: pre-wrap;
  pointer-events: none;
}
</style>
