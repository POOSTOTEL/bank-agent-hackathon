<script setup lang="ts">
import type { TurnStep } from '@/shared/api/types'
import { formatDuration } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'

import SourceList from './SourceList.vue'

defineProps<{ steps: TurnStep[] }>()

const toolLabels: Record<string, string> = ru.steps.tool

function stepTitle(step: TurnStep): string {
  if (step.type === 'TOOL_CALL' && step.tool !== null) {
    return toolLabels[step.tool] ?? step.tool
  }
  return ru.steps.type[step.type]
}

function formatArgument(value: unknown): string {
  return typeof value === 'string' ? value : JSON.stringify(value)
}
</script>

<template>
  <details v-if="steps.length > 0" class="steps" data-test="steps">
    <summary class="steps__summary">{{ ru.steps.title(steps.length) }}</summary>
    <ol class="steps__list">
      <li
        v-for="step in steps"
        :key="step.stepId"
        class="step"
        :class="{ 'step--failed': step.status === 'FAILED' }"
        data-test="step"
      >
        <p class="step__head">
          <span class="step__number">{{ step.number }}.</span>
          <span class="step__title">{{ stepTitle(step) }}</span>
          <code v-if="step.tool !== null" class="step__tool">{{ step.tool }}</code>
          <span class="step__status" data-test="step-status">
            {{ ru.steps.status[step.status] }}
          </span>
          <span class="step__duration" data-test="step-duration">
            {{ formatDuration(step.durationMs) }}
          </span>
        </p>
        <dl v-if="Object.keys(step.arguments).length > 0" class="step__arguments">
          <div v-for="(value, name) in step.arguments" :key="name">
            <dt>{{ name }}</dt>
            <dd>{{ formatArgument(value) }}</dd>
          </div>
        </dl>
        <p v-if="step.summary !== null" class="step__summary" data-test="step-summary">
          {{ step.summary }}
        </p>
        <p v-if="step.error !== null" class="step__error" data-test="step-error">
          {{ ru.steps.error }} {{ step.error.message }}
        </p>
        <SourceList :sources="step.sources" />
      </li>
    </ol>
  </details>
</template>

<style scoped>
.steps {
  font-size: var(--font-size-sm);
}

.steps__summary {
  display: flex;
  align-items: center;
  min-height: var(--size-touch);
  width: fit-content;
  padding: 0 var(--space-2);
  border-radius: var(--radius-sm);
  color: var(--color-accent);
  font-weight: var(--font-weight-medium);
  cursor: pointer;
}

.steps__summary::before {
  content: '▸';
  margin-right: var(--space-2);
}

.steps[open] .steps__summary::before {
  content: '▾';
}

.steps__summary::-webkit-details-marker {
  display: none;
}

.steps__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.step {
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.step--failed {
  border-color: var(--color-danger);
}

.step__head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: var(--space-2);
}

.step__title {
  font-weight: var(--font-weight-medium);
}

.step__tool,
.step__arguments {
  font-family: var(--font-family-mono);
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.step__status {
  color: var(--color-success);
}

.step--failed .step__status,
.step__error {
  color: var(--color-danger);
}

.step__duration {
  margin-left: auto;
  color: var(--color-text-muted);
  white-space: nowrap;
}

.step__arguments {
  margin-top: var(--space-1);
}

.step__arguments div {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.step__arguments dt::after {
  content: ':';
}

.step__summary,
.step__error {
  margin-top: var(--space-1);
}
</style>
