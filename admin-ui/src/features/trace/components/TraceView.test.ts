import { flushPromises, mount } from '@vue/test-utils'
import { createMemoryHistory } from 'vue-router'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { ADMIN_BASE, createAdminRouter } from '@/app/router'
import type { AuditEvent, TurnTrace } from '@/shared/api/types'

import TraceView from './TraceView.vue'

const LLM_CALL: AuditEvent = {
  eventId: 'e-1',
  occurredAt: '2026-12-02T10:00:00Z',
  service: 'agent-processor',
  type: 'LLM_CALL',
  clientId: 7,
  userId: null,
  chatId: 'c-1',
  turnId: 't-1',
  traceId: 'tr-1',
  payload: {
    profile: 'fast',
    model: 'qwen-72b',
    promptVersion: 'agent-v3',
    promptTokens: 120,
    completionTokens: 30,
    latencyMs: 1500,
    outcome: 'TOOL_CALLS',
  },
}

function trace(overrides: Partial<TurnTrace>): TurnTrace {
  return {
    turnId: 't-1',
    chatId: 'c-1',
    clientId: 7,
    status: 'COMPLETED',
    steps: [],
    calls: [LLM_CALL],
    auditPending: false,
    ...overrides,
  }
}

async function mountTrace(body: TurnTrace) {
  vi.stubGlobal(
    'fetch',
    vi.fn(() => Promise.resolve(new Response(JSON.stringify(body), { headers: { 'Content-Type': 'application/json' } }))),
  )
  const router = createAdminRouter(createMemoryHistory(ADMIN_BASE))
  const wrapper = mount(TraceView, { props: { turnId: 't-1' }, global: { plugins: [router] } })
  await flushPromises()
  return wrapper
}

describe('TraceView', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('traceViewShowsModelPromptVersionAndLatencyOfLlmCalls', async () => {
    const wrapper = await mountTrace(trace({}))

    const details = wrapper.get('[data-test="call-details"]').text()

    expect(details).toContain('qwen-72b')
    expect(details).toContain('fast')
    expect(details).toContain('agent-v3')
    expect(details).toContain('1,5 с')
    expect(details).toContain('120 / 30')
  })

  it('traceViewShowsAuditPendingNotice', async () => {
    const wrapper = await mountTrace(trace({ calls: [], auditPending: true }))

    expect(wrapper.find('[data-test="audit-pending"]').exists()).toBe(true)
  })

  it('traceViewHidesAuditPendingNoticeWhenCallsArrived', async () => {
    const wrapper = await mountTrace(trace({}))

    expect(wrapper.find('[data-test="audit-pending"]').exists()).toBe(false)
  })

  it('traceViewShowsErrorWhenTurnIsUnknown', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          new Response(JSON.stringify({ status: 404, code: 'TURN_NOT_FOUND', detail: 'Ход не найден.' }), {
            status: 404,
            headers: { 'Content-Type': 'application/problem+json' },
          }),
        ),
      ),
    )
    const router = createAdminRouter(createMemoryHistory(ADMIN_BASE))
    const wrapper = mount(TraceView, { props: { turnId: 'nope' }, global: { plugins: [router] } })
    await flushPromises()

    expect(wrapper.get('[data-test="trace-error"]').text()).toContain('Ход не найден.')
  })
})
