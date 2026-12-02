import { mount } from '@vue/test-utils'
import { ref } from 'vue'
import { describe, expect, it, vi } from 'vitest'

import { ru } from '@/shared/i18n/ru'

import GrafanaFrame from './GrafanaFrame.vue'

const availability = vi.hoisted(() => ({ value: null as unknown }))

vi.mock('../grafanaAvailability', () => ({
  useGrafanaAvailability: () => ({ available: availability.value }),
}))

function mountFrame(available: boolean | null, props: { uid: string; vars?: Record<string, string>; panelId?: number }) {
  availability.value = ref(available)
  return mount(GrafanaFrame, { props: { title: 'Panel', ...props } })
}

describe('GrafanaFrame', () => {
  it('grafanaFrameShowsPlaceholderWhenGrafanaIsDown', () => {
    const wrapper = mountFrame(false, { uid: 'bank-agent-logs' })

    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.get('[data-test="grafana-disabled"]').text()).toBe(ru.grafana.disabled)
  })

  it('grafanaFrameBuildsKioskUrlWithVariables', () => {
    const wrapper = mountFrame(true, { uid: 'bank-agent-logs', vars: { traceId: 'abc', service: '' } })

    const src = new URL(wrapper.get('iframe').attributes('src') ?? '', 'http://localhost')
    expect(src.pathname).toBe('/grafana/d/bank-agent-logs/_')
    expect(src.searchParams.get('kiosk')).toBe('true')
    expect(src.searchParams.get('var-traceId')).toBe('abc')
    expect(src.searchParams.has('var-service')).toBe(false)
  })

  it('grafanaFrameEmbedsSinglePanelThroughDSolo', () => {
    const wrapper = mountFrame(true, { uid: 'bank-agent-agent-llm', panelId: 6 })

    const src = new URL(wrapper.get('iframe').attributes('src') ?? '', 'http://localhost')
    expect(src.pathname).toBe('/grafana/d-solo/bank-agent-agent-llm/_')
    expect(src.searchParams.get('panelId')).toBe('6')
  })

  it('grafanaFrameWaitsForAvailabilityCheck', () => {
    const wrapper = mountFrame(null, { uid: 'bank-agent-logs' })

    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.find('[data-test="grafana-disabled"]').exists()).toBe(false)
  })
})
