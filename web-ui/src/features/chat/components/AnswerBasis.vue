<script setup lang="ts">
import type { AnswerFact, Assumption, DataGap } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'

import SourceList from './SourceList.vue'

defineProps<{ facts: AnswerFact[]; assumptions: Assumption[]; gaps: DataGap[] }>()
</script>

<template>
  <div v-if="facts.length + assumptions.length + gaps.length > 0" class="basis">
    <section v-if="facts.length > 0" class="basis__block basis__block--facts" data-test="facts">
      <h4 class="basis__title">{{ ru.answer.facts }}</h4>
      <ul class="basis__list">
        <li v-for="(fact, index) in facts" :key="index" data-test="fact">
          <p>{{ fact.text }}</p>
          <SourceList :sources="fact.sources" />
          <p v-if="fact.sources.length === 0" class="basis__note">{{ ru.answer.noSource }}</p>
        </li>
      </ul>
    </section>

    <section
      v-if="assumptions.length > 0"
      class="basis__block basis__block--assumptions"
      data-test="assumptions"
    >
      <h4 class="basis__title">{{ ru.answer.assumptions }}</h4>
      <ul class="basis__list">
        <li v-for="(assumption, index) in assumptions" :key="index" data-test="assumption">
          <p>{{ assumption.text }}</p>
          <p v-if="assumption.basis !== null" class="basis__note">
            {{ ru.answer.basis }} {{ assumption.basis }}
          </p>
          <p v-if="assumption.caveat !== null" class="basis__note">
            {{ ru.answer.caveat }} {{ assumption.caveat }}
          </p>
        </li>
      </ul>
    </section>

    <section v-if="gaps.length > 0" class="basis__block basis__block--gaps" data-test="gaps">
      <h4 class="basis__title">{{ ru.answer.gaps }}</h4>
      <ul class="basis__list">
        <li v-for="(gap, index) in gaps" :key="index" data-test="gap">
          <p>{{ gap.text }}</p>
          <p v-if="gap.impact !== null" class="basis__note">
            {{ ru.answer.impact }} {{ gap.impact }}
          </p>
        </li>
      </ul>
    </section>
  </div>
</template>

<style scoped>
.basis {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.basis__block {
  padding: var(--space-3);
  border-radius: var(--radius-md);
  border-left: var(--space-1) solid;
  font-size: var(--font-size-sm);
}

.basis__block--facts {
  background: var(--color-success-soft);
  border-color: var(--color-success);
}

.basis__block--assumptions {
  background: var(--color-warning-soft);
  border-color: var(--color-warning);
}

.basis__block--gaps {
  background: var(--color-surface-muted);
  border-color: var(--color-border-strong);
}

.basis__title {
  margin-bottom: var(--space-2);
  font-size: var(--font-size-sm);
  font-weight: var(--font-weight-bold);
}

.basis__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.basis__note {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}
</style>
