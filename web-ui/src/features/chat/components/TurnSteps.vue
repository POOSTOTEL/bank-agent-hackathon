<script setup lang="ts">
import type { TurnStep } from '@/shared/api/types'
import { formatDuration } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import IconChevron from '@/shared/ui/icons/IconChevron.vue'
import StatusDot from '@/shared/ui/StatusDot.vue'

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
    <summary class="steps__summary">
      {{ ru.steps.title(steps.length) }}
      <IconChevron class="steps__chevron" />
    </summary>
    <ol class="steps__list">
      <li
        v-for="step in steps"
        :key="step.stepId"
        class="step"
        :class="{ 'step--failed': step.status === 'FAILED' }"
        data-test="step"
      >
        <p class="step__head">
          <StatusDot :tone="step.status === 'FAILED' ? 'danger' : 'success'" />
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
  gap: var(--space-1);
  width: fit-content;
  min-height: var(--size-touch);
  padding: 0 var(--space-3);
  border-radius: var(--radius-pill);
  background: var(--color-accent-soft);
  color: var(--color-accent-text);
  font-weight: var(--font-weight-medium);
  list-style: none;
  cursor: pointer;
}

.steps__summary::-webkit-details-marker {
  display: none;
}

.steps__chevron {
  transition: transform var(--duration-fast);
}

.steps[open] .steps__chevron {
  transform: rotate(180deg);
}

.steps__list {
  display: flex;
  flex-direction: column;
  margin-top: var(--space-2);
  overflow: hidden;
  border-radius: var(--radius-md);
  background: var(--color-surface-muted);
}

.step {
  padding: var(--space-3);
}

.step + .step {
  border-top: 1px solid var(--color-border);
}

.step__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
}

.step__number {
  color: var(--color-text-muted);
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
  font-size: var(--font-size-xs);
  color: var(--color-success);
}

.step--failed .step__status,
.step__error {
  color: var(--color-danger);
}

.step__duration {
  margin-left: auto;
  font-size: var(--font-size-xs);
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
