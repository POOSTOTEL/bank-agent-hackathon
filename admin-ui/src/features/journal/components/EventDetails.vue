<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import { ROUTE } from '@/app/router'
import type { AuditEvent } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'

import { payloadEntries, summarizeAuditEvent } from '../eventSummary'

const props = defineProps<{ event: AuditEvent }>()

const identifiers = computed(() =>
  [
    { name: 'clientId', value: props.event.clientId },
    { name: 'chatId', value: props.event.chatId },
    { name: 'turnId', value: props.event.turnId },
    { name: 'traceId', value: props.event.traceId },
  ].filter((entry) => entry.value !== null),
)
</script>

<template>
  <p>{{ summarizeAuditEvent(event) }}</p>
  <p class="links">
    <RouterLink
      v-if="event.turnId !== null"
      :to="{ name: ROUTE.trace, params: { turnId: event.turnId } }"
      data-test="trace-link"
    >
      {{ ru.journal.traceLink }}
    </RouterLink>
    <RouterLink
      v-if="event.traceId !== null"
      :to="{ name: ROUTE.logs, query: { traceId: event.traceId } }"
      data-test="logs-link"
    >
      {{ ru.journal.logsLink }}
    </RouterLink>
  </p>
  <details class="payload">
    <summary>{{ ru.journal.payload }}</summary>
    <dl>
      <div v-for="entry in payloadEntries(event.payload)" :key="entry.name">
        <dt>{{ entry.name }}</dt>
        <dd>{{ entry.value }}</dd>
      </div>
      <div v-for="entry in identifiers" :key="entry.name">
        <dt>{{ entry.name }}</dt>
        <dd>{{ entry.value }}</dd>
      </div>
    </dl>
  </details>
</template>

<style scoped>
.links {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
}

.links a {
  display: inline-flex;
  align-items: center;
  min-height: var(--size-touch);
}

.payload summary {
  display: flex;
  align-items: center;
  min-height: var(--size-touch);
  width: fit-content;
  color: var(--color-accent);
  cursor: pointer;
}

.payload dl {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-family: var(--font-family-mono);
  font-size: var(--font-size-xs);
}

.payload dt {
  color: var(--color-text-muted);
}

@media (min-width: 768px) {
  .payload dl div {
    display: flex;
    gap: var(--space-2);
  }

  .payload dt::after {
    content: ':';
  }
}
</style>
