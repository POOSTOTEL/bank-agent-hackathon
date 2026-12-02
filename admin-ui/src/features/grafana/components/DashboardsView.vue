<script setup lang="ts">
import { ref } from 'vue'

import { ru } from '@/shared/i18n/ru'

import GrafanaFrame from './GrafanaFrame.vue'

const DASHBOARD_UIDS = ['bank-agent-services', 'bank-agent-agent-llm', 'bank-agent-audit'] as const

const selected = ref<(typeof DASHBOARD_UIDS)[number]>(DASHBOARD_UIDS[0])
</script>

<template>
  <section class="dashboards">
    <h1>{{ ru.grafana.dashboardsTitle }}</h1>
    <div class="switcher" role="group" :aria-label="ru.grafana.dashboardSwitcher">
      <button
        v-for="uid in DASHBOARD_UIDS"
        :key="uid"
        type="button"
        class="switch"
        :aria-pressed="selected === uid"
        :data-test="`dashboard-${uid}`"
        @click="selected = uid"
      >
        {{ ru.grafana.dashboard[uid] }}
      </button>
    </div>
    <div class="frame-box">
      <GrafanaFrame :key="selected" :uid="selected" :title="ru.grafana.dashboard[selected]" />
    </div>
  </section>
</template>

<style scoped>
.dashboards {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  height: 100%;
}

.switcher {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.switch {
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-4);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-pill);
  background: var(--color-surface);
  cursor: pointer;
}

.switch[aria-pressed='true'] {
  border-color: var(--color-accent);
  background: var(--color-accent-soft);
  font-weight: var(--font-weight-bold);
}

.frame-box {
  flex: 1;
  min-height: 480px;
}
</style>
