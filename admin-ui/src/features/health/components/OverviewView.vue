<script setup lang="ts">
import { onMounted, ref } from 'vue'

import GrafanaFrame from '@/features/grafana/components/GrafanaFrame.vue'
import { describeError } from '@/shared/api/http'
import type { ServiceHealth } from '@/shared/api/types'
import { formatDuration } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { getServicesHealth } from '../api/healthApi'

/** Panel ids come from infra/grafana/dashboards/*.json. */
const PANELS = [
  { uid: 'bank-agent-agent-llm', panelId: 6, title: ru.overview.panelTurns },
  { uid: 'bank-agent-agent-llm', panelId: 7, title: ru.overview.panelTurnP95 },
  { uid: 'bank-agent-services', panelId: 7, title: ru.overview.panelErrors },
  { uid: 'bank-agent-agent-llm', panelId: 17, title: ru.overview.panelTokens },
] as const

const services = ref<ServiceHealth[]>([])
const loading = ref(false)
const error = ref<string | null>(null)

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    services.value = await getServicesHealth()
  } catch (failure) {
    error.value = describeError(failure)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="overview">
    <h1>{{ ru.overview.title }}</h1>

    <div class="panel">
      <div class="panel-head">
        <h2>{{ ru.overview.servicesTitle }}</h2>
        <AppButton :busy="loading" data-test="health-refresh" @click="load()">
          {{ ru.overview.refresh }}
        </AppButton>
      </div>
      <InlineNotice v-if="error !== null" retryable data-test="health-error" @retry="load()">
        {{ error }}
      </InlineNotice>
      <table v-if="services.length > 0" class="health" data-test="health-table">
        <thead>
          <tr>
            <th scope="col">{{ ru.overview.columnService }}</th>
            <th scope="col">{{ ru.overview.columnState }}</th>
            <th scope="col">{{ ru.overview.columnLatency }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="service in services" :key="service.service" data-test="health-row">
            <th scope="row">{{ service.service }}</th>
            <td :class="service.state === 'UP' ? 'up' : 'down'">
              {{ service.state === 'UP' ? ru.overview.up : ru.overview.down }}
            </td>
            <td>{{ formatDuration(service.latencyMs) }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <h2>{{ ru.overview.panelsTitle }}</h2>
    <div class="panels">
      <div v-for="panel in PANELS" :key="`${panel.uid}-${panel.panelId}`" class="panel-frame">
        <GrafanaFrame :uid="panel.uid" :panel-id="panel.panelId" :title="panel.title" />
      </div>
    </div>
  </section>
</template>

<style scoped>
.overview {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.panel {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}

.health {
  width: 100%;
  border-collapse: collapse;
}

.health th,
.health td {
  padding: var(--space-2) var(--space-3);
  border-bottom: 1px solid var(--color-border);
  text-align: left;
}

.up {
  color: var(--color-success);
  font-weight: var(--font-weight-medium);
}

.down {
  color: var(--color-danger);
  font-weight: var(--font-weight-bold);
}

.panels {
  display: grid;
  gap: var(--space-4);
}

.panel-frame {
  height: 280px;
}

@media (min-width: 1280px) {
  .panels {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
