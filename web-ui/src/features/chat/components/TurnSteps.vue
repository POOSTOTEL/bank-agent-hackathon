<script setup lang="ts">
import { computed, ref, useId } from 'vue'

import type { TurnStep } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import IconChevron from '@/shared/ui/icons/IconChevron.vue'
import MoneyText from '@/shared/ui/MoneyText.vue'
import StatusDot from '@/shared/ui/StatusDot.vue'

import { assistantSteps } from '../assistantSteps'
import SourceList from './SourceList.vue'

/**
 * What the assistant did for the answer, collapsed into one row under it. The list opens below the
 * row, so the text the user reads above it stays in place.
 */
const props = defineProps<{ steps: TurnStep[] }>()

const expanded = ref(false)
const listId = useId()
const items = computed(() => assistantSteps(props.steps))
</script>

<template>
  <section v-if="items.length > 0" class="steps" data-test="steps">
    <button
      type="button"
      class="steps__toggle"
      :aria-expanded="expanded"
      :aria-controls="listId"
      data-test="steps-toggle"
      @click="expanded = !expanded"
    >
      <span>{{ ru.steps.title }} · {{ items.length }}</span>
      <IconChevron class="steps__chevron" />
    </button>
    <ol v-show="expanded" :id="listId" class="steps__list" data-test="steps-list">
      <li
        v-for="item in items"
        :key="item.id"
        class="step"
        :class="{ 'step--failed': item.failed }"
        data-test="step"
      >
        <p class="step__head">
          <StatusDot :tone="item.failed ? 'danger' : 'success'" />
          <span class="step__title" data-test="step-title">{{ item.title }}</span>
        </p>
        <p v-if="item.result !== null" class="step__result" data-test="step-result">
          <MoneyText :text="item.result" />
        </p>
        <p v-if="item.stopped" class="step__stopped" data-test="step-stopped">{{ ru.steps.stopped }}</p>
        <SourceList :sources="item.sources" hide-api />
      </li>
    </ol>
  </section>
</template>

<style scoped>
.steps {
  font-size: var(--font-size-sm);
}

.steps__toggle {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  width: fit-content;
  min-height: var(--size-touch);
  padding: 0 var(--space-3);
  border: 0;
  border-radius: var(--radius-pill);
  background: var(--color-accent-soft);
  color: var(--color-accent-text);
  font-weight: var(--font-weight-medium);
  cursor: pointer;
}

.steps__chevron {
  transition: transform var(--duration-fast);
}

.steps__toggle[aria-expanded='true'] .steps__chevron {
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
  align-items: center;
  gap: var(--space-2);
}

.step__title {
  min-width: 0;
  font-weight: var(--font-weight-medium);
}

.step__result,
.step__stopped {
  margin-top: var(--space-1);
  color: var(--color-text-muted);
}

.step--failed .step__result,
.step__stopped {
  color: var(--color-danger);
}
</style>
