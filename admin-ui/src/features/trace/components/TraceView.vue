<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { ROUTE } from '@/app/router'
import { describeError } from '@/shared/api/http'
import type { AuditEvent, TurnTrace } from '@/shared/api/types'
import { formatDateTime, formatDuration } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'
import { payloadEntries, summarizeAuditEvent } from '@/features/journal/eventSummary'

import { getTurnTrace } from '../api/traceApi'

const props = defineProps<{ turnId: string }>()

const trace = ref<TurnTrace | null>(null)
const loading = ref(false)
const error = ref<string | null>(null)

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  trace.value = null
  try {
    trace.value = await getTurnTrace(props.turnId)
  } catch (failure) {
    error.value = describeError(failure)
  } finally {
    loading.value = false
  }
}

function field(event: AuditEvent, name: string): string | null {
  const value = event.payload[name]
  return typeof value === 'string' || typeof value === 'number' ? String(value) : null
}

function llmDetails(event: AuditEvent): string {
  const latency = event.payload.latencyMs
  const prompt = field(event, 'promptTokens') ?? ru.common.emptyValue
  const completion = field(event, 'completionTokens') ?? ru.common.emptyValue
  return [
    `${field(event, 'model') ?? ru.common.emptyValue} (${field(event, 'profile') ?? ru.common.emptyValue})`,
    `${ru.trace.prompt} ${field(event, 'promptVersion') ?? ru.common.emptyValue}`,
    typeof latency === 'number' ? formatDuration(latency) : ru.common.emptyValue,
    `${ru.trace.tokens} ${prompt} / ${completion}`,
  ].join(' · ')
}

function callDetails(event: AuditEvent): string {
  return event.type === 'LLM_CALL' ? llmDetails(event) : summarizeAuditEvent(event)
}

onMounted(load)
watch(() => props.turnId, load)
</script>

<template>
  <section class="trace">
    <h1>{{ ru.trace.title }}</h1>
    <p class="actions">
      <RouterLink :to="{ name: ROUTE.journal }">{{ ru.trace.backToJournal }}</RouterLink>
      <AppButton :busy="loading" data-test="trace-refresh" @click="load()">{{ ru.trace.refresh }}</AppButton>
    </p>

    <p v-if="loading" role="status">{{ ru.common.loading }}</p>
    <InlineNotice v-if="error !== null" retryable data-test="trace-error" @retry="load()">
      {{ error }}
    </InlineNotice>

    <template v-if="trace !== null">
      <dl class="meta">
        <div>
          <dt>{{ ru.trace.turn }}</dt>
          <dd>{{ trace.turnId }}</dd>
        </div>
        <div>
          <dt>{{ ru.trace.chat }}</dt>
          <dd>{{ trace.chatId ?? ru.common.emptyValue }}</dd>
        </div>
        <div>
          <dt>{{ ru.trace.client }}</dt>
          <dd>{{ trace.clientId ?? ru.common.emptyValue }}</dd>
        </div>
        <div>
          <dt>{{ ru.trace.status }}</dt>
          <dd>{{ trace.status }}</dd>
        </div>
      </dl>

      <InlineNotice v-if="trace.auditPending" tone="warning" data-test="audit-pending">
        {{ ru.trace.auditPending }}
      </InlineNotice>

      <h2>{{ ru.trace.stepsTitle }}</h2>
      <p v-if="trace.steps.length === 0" class="muted">{{ ru.trace.noSteps }}</p>
      <ol class="steps">
        <li v-for="step in trace.steps" :key="step.stepId" class="step" data-test="trace-step">
          <p class="step-title">
            {{ step.number }}. {{ ru.trace.stepType[step.type] }}
            <template v-if="step.tool !== null">· {{ step.tool }}</template>
            · {{ step.status === 'FAILED' ? ru.trace.stepFailed : ru.trace.stepSucceeded }}
            · {{ formatDuration(step.durationMs) }}
          </p>
          <p v-if="step.summary !== null">{{ step.summary }}</p>
          <p v-if="step.error !== null" class="error-text">{{ step.error.code }}: {{ step.error.message }}</p>
        </li>
      </ol>

      <h2>{{ ru.trace.callsTitle }}</h2>
      <p v-if="trace.calls.length === 0" class="muted">{{ ru.trace.noCalls }}</p>
      <ul class="calls">
        <li v-for="call in trace.calls" :key="call.eventId" class="call" :data-test="`call-${call.type}`">
          <p class="call-title">
            <time :datetime="call.occurredAt">{{ formatDateTime(call.occurredAt) }}</time>
            · {{ ru.journal.type[call.type] }} · {{ call.service }}
          </p>
          <p data-test="call-details">{{ callDetails(call) }}</p>
          <details class="payload">
            <summary>{{ ru.journal.payload }}</summary>
            <dl>
              <div v-for="entry in payloadEntries(call.payload)" :key="entry.name">
                <dt>{{ entry.name }}</dt>
                <dd>{{ entry.value }}</dd>
              </div>
            </dl>
          </details>
          <RouterLink v-if="call.traceId !== null" :to="{ name: ROUTE.logs, query: { traceId: call.traceId } }">
            {{ ru.trace.logsLink }}
          </RouterLink>
        </li>
      </ul>
    </template>
  </section>
</template>

<style scoped>
.trace {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-4);
}

.meta {
  display: grid;
  gap: var(--space-2);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.meta dt {
  color: var(--color-text-muted);
  font-size: var(--font-size-sm);
}

.steps,
.calls {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.step,
.call {
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.step-title,
.call-title {
  font-weight: var(--font-weight-medium);
}

.muted {
  color: var(--color-text-muted);
}

.error-text {
  color: var(--color-danger);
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
  font-family: var(--font-family-mono);
  font-size: var(--font-size-xs);
}

.payload dt {
  color: var(--color-text-muted);
}

@media (min-width: 768px) {
  .meta {
    grid-template-columns: repeat(4, 1fr);
  }
}
</style>
