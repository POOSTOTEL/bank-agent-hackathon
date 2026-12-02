<script setup lang="ts">
import type { AnswerFact, Assumption, DataGap } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import MoneyText from '@/shared/ui/MoneyText.vue'
import StatusDot from '@/shared/ui/StatusDot.vue'

import SourceList from './SourceList.vue'

defineProps<{ facts: AnswerFact[]; assumptions: Assumption[]; gaps: DataGap[] }>()
</script>

<template>
  <div v-if="facts.length + assumptions.length + gaps.length > 0" class="basis">
    <section v-if="facts.length > 0" class="basis__block basis__block--facts" data-test="facts">
      <h4 class="basis__title"><StatusDot tone="success" />{{ ru.answer.facts }}</h4>
      <ul class="basis__list">
        <li v-for="(fact, index) in facts" :key="index" data-test="fact">
          <p><MoneyText :text="fact.text" /></p>
          <SourceList :sources="fact.sources" hide-api />
          <p v-if="fact.sources.length === 0" class="basis__note">{{ ru.answer.noSource }}</p>
        </li>
      </ul>
    </section>

    <section
      v-if="assumptions.length > 0"
      class="basis__block basis__block--assumptions"
      data-test="assumptions"
    >
      <h4 class="basis__title"><StatusDot tone="warning" />{{ ru.answer.assumptions }}</h4>
      <ul class="basis__list">
        <li v-for="(assumption, index) in assumptions" :key="index" data-test="assumption">
          <p><MoneyText :text="assumption.text" /></p>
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
      <h4 class="basis__title"><StatusDot tone="muted" />{{ ru.answer.gaps }}</h4>
      <ul class="basis__list">
        <li v-for="(gap, index) in gaps" :key="index" data-test="gap">
          <p><MoneyText :text="gap.text" /></p>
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
  background: var(--color-surface-muted);
  font-size: var(--font-size-sm);
}

.basis__title {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-2);
  font-size: var(--font-size-xs);
  font-weight: var(--font-weight-bold);
  letter-spacing: var(--letter-spacing-caps);
  text-transform: uppercase;
  color: var(--color-text-muted);
}

.basis__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.basis__list > li + li {
  padding-top: var(--space-2);
  border-top: 1px solid var(--color-border);
}

.basis__note {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}
</style>
