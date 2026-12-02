import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

function stubFetch(response: () => Promise<Response>): ReturnType<typeof vi.fn> {
  const fetchMock = vi.fn(response)
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

async function freshAvailability() {
  vi.resetModules()
  return (await import('./grafanaAvailability')).useGrafanaAvailability()
}

describe('grafanaAvailability', () => {
  beforeEach(() => vi.resetModules())
  afterEach(() => vi.unstubAllGlobals())

  it('grafanaIsAvailableWhenHealthAnswersJsonWithDatabase', async () => {
    stubFetch(() => Promise.resolve(Response.json({ database: 'ok', version: '12' })))

    const { available } = await freshAvailability()

    expect(available.value).toBeNull()
    await flushPromises()
    expect(available.value).toBe(true)
  })

  it('grafanaIsUnavailableWhenEdgeAnswersWithHtmlFallback', async () => {
    stubFetch(() => Promise.resolve(new Response('<!doctype html><html></html>', { headers: { 'Content-Type': 'text/html' } })))

    const { available } = await freshAvailability()
    await flushPromises()

    expect(available.value).toBe(false)
  })

  it('grafanaIsUnavailableWhenRequestFails', async () => {
    stubFetch(() => Promise.reject(new TypeError('offline')))

    const { available } = await freshAvailability()
    await flushPromises()

    expect(available.value).toBe(false)
  })

  it('grafanaIsCheckedOnlyOncePerPageLoad', async () => {
    const fetchMock = stubFetch(() => Promise.resolve(Response.json({ database: 'ok' })))
    const { useGrafanaAvailability } = await import('./grafanaAvailability')

    useGrafanaAvailability()
    useGrafanaAvailability()
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(1)
  })
})
