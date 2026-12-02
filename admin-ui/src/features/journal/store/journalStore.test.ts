import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { AuditEvent, AuditEventPage } from '@/shared/api/types'

import { EMPTY_JOURNAL_FILTERS, useJournalStore } from './journalStore'

function event(eventId: string): AuditEvent {
  return {
    eventId,
    occurredAt: '2026-12-02T10:00:00Z',
    service: 'agent-processor',
    type: 'LLM_CALL',
    clientId: 7,
    userId: null,
    chatId: 'c-1',
    turnId: 't-1',
    traceId: 'tr-1',
    payload: {},
  }
}

function stubPages(...pages: AuditEventPage[]): ReturnType<typeof vi.fn> {
  const queue = [...pages]
  const fetchMock = vi.fn(() =>
    Promise.resolve(
      new Response(JSON.stringify(queue.shift()), { headers: { 'Content-Type': 'application/json' } }),
    ),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function requestedUrl(fetchMock: ReturnType<typeof vi.fn>, call: number): URL {
  const url = (fetchMock.mock.calls[call] as unknown[])[0] as string
  return new URL(url, 'http://localhost')
}

describe('journalStore', () => {
  beforeEach(() => setActivePinia(createPinia()))
  afterEach(() => vi.unstubAllGlobals())

  it('journalStoreLoadsNextPageByCursor', async () => {
    const fetchMock = stubPages(
      { items: [event('e-1')], nextCursor: 'cur-1' },
      { items: [event('e-2')], nextCursor: null },
    )
    const store = useJournalStore()

    await store.applyFilters(EMPTY_JOURNAL_FILTERS)
    await store.loadMore()

    expect(requestedUrl(fetchMock, 0).searchParams.has('cursor')).toBe(false)
    expect(requestedUrl(fetchMock, 1).searchParams.get('cursor')).toBe('cur-1')
    expect(store.events.map((item) => item.eventId)).toEqual(['e-1', 'e-2'])
    expect(store.nextCursor).toBeNull()
  })

  it('journalStoreSendsAllFilters', async () => {
    const fetchMock = stubPages({ items: [], nextCursor: null })
    const store = useJournalStore()

    await store.applyFilters({
      type: 'TOOL_CALL',
      clientId: '42',
      chatId: 'chat-9',
      turnId: 'turn-9',
      traceId: 'trace-9',
      from: '2026-12-01T10:00',
      to: '2026-12-02T10:00',
    })

    const params = requestedUrl(fetchMock, 0).searchParams
    expect(Object.fromEntries(params)).toEqual({
      type: 'TOOL_CALL',
      clientId: '42',
      chatId: 'chat-9',
      turnId: 'turn-9',
      traceId: 'trace-9',
      from: new Date('2026-12-01T10:00').toISOString(),
      to: new Date('2026-12-02T10:00').toISOString(),
    })
  })

  it('journalStoreShowsErrorTextWhenRequestFails', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('offline'))))
    const store = useJournalStore()

    await store.applyFilters(EMPTY_JOURNAL_FILTERS)

    expect(store.error).toContain('Нет связи')
    expect(store.loading).toBe(false)
  })
})
