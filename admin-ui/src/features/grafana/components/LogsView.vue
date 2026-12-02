<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { ROUTE } from '@/app/router'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'

import GrafanaFrame from './GrafanaFrame.vue'

const LOGS_DASHBOARD_UID = 'bank-agent-logs'

const route = useRoute()
const router = useRouter()

const traceId = computed(() => (typeof route.query.traceId === 'string' ? route.query.traceId : ''))
const input = ref(traceId.value)
watch(traceId, (value) => {
  input.value = value
})

function applyTraceId(value: string): void {
  void router.replace({ name: ROUTE.logs, query: value.trim() === '' ? {} : { traceId: value.trim() } })
}
</script>

<template>
  <section class="logs">
    <h1>{{ ru.grafana.logsTitle }}</h1>
    <form class="filter" @submit.prevent="applyTraceId(input)">
      <label class="field">
        <span>{{ ru.grafana.traceIdLabel }}</span>
        <input v-model="input" type="text" data-test="logs-trace-id" />
      </label>
      <AppButton variant="primary" type="submit">{{ ru.grafana.apply }}</AppButton>
      <AppButton @click="applyTraceId('')">{{ ru.grafana.reset }}</AppButton>
    </form>
    <div class="frame-box">
      <GrafanaFrame
        :uid="LOGS_DASHBOARD_UID"
        :vars="{ traceId }"
        :title="ru.grafana.logsTitle"
      />
    </div>
  </section>
</template>

<style scoped>
.logs {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  height: 100%;
}

.filter {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: var(--space-2);
}

.field {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  flex: 1 1 16rem;
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.field input {
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  color: var(--color-text);
}

.frame-box {
  flex: 1;
  min-height: 480px;
}
</style>
