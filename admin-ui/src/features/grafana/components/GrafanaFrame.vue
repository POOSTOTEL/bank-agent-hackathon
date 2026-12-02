<script setup lang="ts">
import { computed } from 'vue'

import { ru } from '@/shared/i18n/ru'

import { useGrafanaAvailability } from '../grafanaAvailability'

const GRAFANA_BASE = '/grafana'
/** Grafana ignores the dashboard slug, any path segment works. */
const SLUG_PLACEHOLDER = '_'

const props = defineProps<{
  uid: string
  vars?: Record<string, string>
  /** Shows one panel of the dashboard (`d-solo`) instead of the whole dashboard. */
  panelId?: number
  title: string
}>()

const { available } = useGrafanaAvailability()

const src = computed(() => {
  const params = new URLSearchParams()
  if (props.panelId !== undefined) {
    params.set('panelId', String(props.panelId))
  }
  params.set('kiosk', 'true')
  for (const [name, value] of Object.entries(props.vars ?? {})) {
    if (value !== '') {
      params.set(`var-${name}`, value)
    }
  }
  const view = props.panelId === undefined ? 'd' : 'd-solo'
  return `${GRAFANA_BASE}/${view}/${encodeURIComponent(props.uid)}/${SLUG_PLACEHOLDER}?${params.toString()}`
})
</script>

<template>
  <iframe v-if="available === true" class="frame" :src="src" :title="title" loading="lazy" />
  <p v-else-if="available === false" class="placeholder" data-test="grafana-disabled">
    {{ ru.grafana.disabled }}
  </p>
  <p v-else class="placeholder" role="status">{{ ru.grafana.checking }}</p>
</template>

<style scoped>
.frame {
  display: block;
  width: 100%;
  height: 100%;
  min-height: 240px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 120px;
  padding: var(--space-4);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  text-align: center;
}
</style>
