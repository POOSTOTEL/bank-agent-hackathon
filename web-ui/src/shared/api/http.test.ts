import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ru } from '@/shared/i18n/ru'
import { FakeServer, gatewayPage, ok, problem } from '@/test/fakeServer'

import {
  apiRequest,
  ApiError,
  describeError,
  isRetryable,
  setSessionToken,
  setUnauthorizedHandler,
} from './http'

describe('apiRequest', () => {
  let server: FakeServer

  beforeEach(() => {
    server = new FakeServer()
    server.install()
  })

  afterEach(() => {
    setSessionToken(null)
    setUnauthorizedHandler(null)
  })

  it('sendsSessionTokenLanguageAndQueryToFacadePrefix', async () => {
    server.on('GET', /^\/audit\/events$/, ok({ items: [], nextCursor: null }))
    setSessionToken('token-1')

    await apiRequest('GET', '/audit/events', { query: { type: 'ERROR', cursor: undefined, chatId: '' } })

    const [request] = server.requests
    expect(request?.headers.get('Authorization')).toBe('Bearer token-1')
    expect(request?.headers.get('Accept-Language')).toBe('ru')
    expect(request?.query.toString()).toBe('type=ERROR')
  })

  it('sendsJsonBodyWithContentType', async () => {
    server.on('POST', /^\/sessions$/, ok({}, 201))

    await apiRequest('POST', '/sessions', { json: { clientId: 2000000020 } })

    expect(server.requests[0]?.headers.get('Content-Type')).toBe('application/json')
    expect(server.requests[0]?.body).toEqual({ clientId: 2000000020 })
  })

  it('turnsProblemDetailIntoApiErrorWithFacadeText', async () => {
    server.on(
      'POST',
      /confirm$/,
      problem(422, 'OTP_INVALID', 'Неверный код подтверждения.', { attemptsLeft: 2 }),
    )

    const error: unknown = await apiRequest('POST', '/payment-intents/x/confirm').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).code).toBe('OTP_INVALID')
    expect((error as ApiError).problem.attemptsLeft).toBe(2)
    expect(describeError(error)).toBe('Неверный код подтверждения.')
  })

  it('turnsNginxBadGatewayPageIntoRetryableMessage', async () => {
    server.on('GET', /^\/chats$/, gatewayPage(502))

    const error: unknown = await apiRequest('GET', '/chats').catch((e: unknown) => e)

    expect(describeError(error)).toBe(ru.errors.GATEWAY_UNAVAILABLE)
    expect(isRetryable(error)).toBe(true)
  })

  it('turnsNginxGatewayTimeoutPageIntoTimeoutMessage', async () => {
    server.on('GET', /^\/chats$/, gatewayPage(504))

    const error: unknown = await apiRequest('GET', '/chats').catch((e: unknown) => e)

    expect(describeError(error)).toBe(ru.errors.GATEWAY_TIMEOUT)
    expect(isRetryable(error)).toBe(true)
  })

  it('treatsUnknownErrorBodyAsUnexpectedAndNotRetryable', async () => {
    server.on('GET', /^\/chats$/, { status: 500, body: { message: 'boom' } })

    const error: unknown = await apiRequest('GET', '/chats').catch((e: unknown) => e)

    expect(describeError(error)).toBe(ru.errors.UNEXPECTED_RESPONSE)
    expect(isRetryable(error)).toBe(false)
  })

  it('turnsNetworkFailureIntoRetryableMessage', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')))

    const error: unknown = await apiRequest('GET', '/chats').catch((e: unknown) => e)

    expect(describeError(error)).toBe(ru.errors.NETWORK_ERROR)
    expect(isRetryable(error)).toBe(true)
  })

  it('callsUnauthorizedHandlerOnlyForRejectedSessionToken', async () => {
    server.on('GET', /^\/chats$/, problem(401, 'UNAUTHORIZED', 'Сессия истекла.'))
    const handler = vi.fn()
    setUnauthorizedHandler(handler)

    await apiRequest('GET', '/chats').catch(() => undefined)
    expect(handler).not.toHaveBeenCalled()

    setSessionToken('stale')
    await apiRequest('GET', '/chats').catch(() => undefined)
    expect(handler).toHaveBeenCalledTimes(1)
  })
})
