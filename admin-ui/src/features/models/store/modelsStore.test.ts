import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { EvalRun } from '@/shared/api/types'

import { EVAL_POLL_INTERVAL_MS, useModelsStore } from './modelsStore'

function run(overrides: Partial<EvalRun>): EvalRun {
  return {
    runId: 'r-1',
    status: 'QUEUED',
    profiles: ['fast'],
    scenarioCount: 3,
    startedAt: '2026-12-02T10:00:00Z',
    finishedAt: null,
    results: [],
    failureReason: null,
    ...overrides,
  }
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('modelsStore', () => {
  beforeEach(() => setActivePinia(createPinia()))
  afterEach(() => vi.unstubAllGlobals())

  it('loadsProfilesFromAdminApi', async () => {
    const fetchMock = vi.fn(() =>
      Promise.resolve(
        json({
          items: [
            {
              id: 'fast',
              model: 'qwen',
              toolMode: 'NATIVE',
              inputPricePerMillionTokens: null,
              outputPricePerMillionTokens: null,
              priceCurrency: null,
            },
          ],
          defaultProfile: 'fast',
        }),
      ),
    )
    vi.stubGlobal('fetch', fetchMock)
    const store = useModelsStore()

    await store.loadProfiles()

    expect(fetchMock).toHaveBeenCalledWith('/api/admin/v1/models', expect.anything())
    expect(store.profiles.map((profile) => profile.id)).toEqual(['fast'])
  })

  it('startsComparisonWithPostAndShowsQueuedRun', async () => {
    const fetchMock = vi.fn(() => Promise.resolve(json(run({}), 202)))
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('setTimeout', vi.fn())
    const store = useModelsStore()

    await store.startComparison(['fast', 'slow'])

    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/admin/v1/evals')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body as string)).toEqual({ profiles: ['fast', 'slow'] })
    expect(store.currentRun?.runId).toBe('r-1')
    expect(store.runs).toHaveLength(1)
  })

  it('keepsPollingAfterFailedRefreshAndStopsOnTerminalStatus', async () => {
    vi.useFakeTimers()
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(json(run({ status: 'RUNNING' })))
      .mockRejectedValueOnce(new TypeError('network down'))
      .mockResolvedValueOnce(json(run({ status: 'COMPLETED', finishedAt: '2026-12-02T10:05:00Z' })))
    vi.stubGlobal('fetch', fetchMock)
    const store = useModelsStore()

    await store.openRun('r-1')
    await vi.advanceTimersByTimeAsync(EVAL_POLL_INTERVAL_MS)
    expect(store.currentRunError).not.toBeNull()
    await vi.advanceTimersByTimeAsync(EVAL_POLL_INTERVAL_MS)
    await vi.advanceTimersByTimeAsync(EVAL_POLL_INTERVAL_MS * 3)

    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(store.currentRun?.status).toBe('COMPLETED')
    expect(store.currentRunError).toBeNull()
    vi.useRealTimers()
  })

  it('showsStartErrorWhenProfileIsUnknown', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(json({ status: 404, code: 'MODEL_PROFILE_NOT_FOUND', detail: 'Профиль не найден.' }, 404)),
      ),
    )
    const store = useModelsStore()

    await store.startComparison(['ghost'])

    expect(store.startError).toBe('Профиль не найден.')
    expect(store.starting).toBe(false)
  })
})
