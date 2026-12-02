import { afterEach, describe, expect, it, vi } from 'vitest'

import { ru } from '@/shared/i18n/ru'

import { ApiError, describeError, http } from './http'

function stubFetch(response: Response): ReturnType<typeof vi.fn> {
  const fetchMock = vi.fn(() => Promise.resolve(response))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function jsonResponse(status: number, body: unknown, contentType = 'application/problem+json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

describe('http', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('sendsGetToAdminPrefixDroppingEmptyQueryValues', async () => {
    const fetchMock = stubFetch(jsonResponse(200, { items: [] }, 'application/json'))

    const result = await http.get<{ items: unknown[] }>('/audit/events', { type: 'ERROR', cursor: undefined, q: '' })

    expect(result).toEqual({ items: [] })
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/admin/v1/audit/events?type=ERROR',
      expect.objectContaining({ method: 'GET' }),
    )
  })

  it('sendsPostJsonBody', async () => {
    const fetchMock = stubFetch(jsonResponse(200, {}, 'application/json'))

    await http.post('/evals', { suite: 'smoke' })

    const init = (fetchMock.mock.calls[0] as unknown as [string, RequestInit])[1]
    expect(init.body).toBe('{"suite":"smoke"}')
    expect(new Headers(init.headers).get('Content-Type')).toBe('application/json')
  })

  it('turnsProblemDetailIntoApiError', async () => {
    stubFetch(
      jsonResponse(422, { type: 'about:blank', status: 422, code: 'VALIDATION_FAILED', detail: 'Неверный фильтр.' }),
    )

    const error: unknown = await http.get('/audit/events').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ code: 'VALIDATION_FAILED', message: 'Неверный фильтр.', status: 422 })
  })

  it('turnsNginxGatewayPageIntoReadableError', async () => {
    stubFetch(new Response('<html>502</html>', { status: 502, headers: { 'Content-Type': 'text/html' } }))

    const error: unknown = await http.get('/services/health').catch((e: unknown) => e)

    expect(error).toMatchObject({ code: 'GATEWAY_UNAVAILABLE', status: 502 })
    expect(describeError(error)).toBe(ru.errors.GATEWAY_UNAVAILABLE)
  })

  it('turnsNetworkFailureIntoReadableError', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')))

    const error: unknown = await http.get('/models').catch((e: unknown) => e)

    expect(error).toMatchObject({ code: 'NETWORK_ERROR', status: 0, message: ru.errors.NETWORK_ERROR })
  })
})
