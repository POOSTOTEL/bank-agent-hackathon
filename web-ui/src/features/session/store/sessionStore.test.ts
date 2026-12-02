import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { apiRequest, setSessionToken, setUnauthorizedHandler } from '@/shared/api/http'
import type { Session } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import { FakeServer, gatewayPage, noContent, ok, problem } from '@/test/fakeServer'

import { useSessionStore } from './sessionStore'

const STORAGE_KEY = 'bank-agent.session'

function session(overrides: Partial<Session> = {}): Session {
  return {
    token: 'token-20',
    clientId: 2000000020,
    userId: 1000000020,
    clientName: 'ИП Демо',
    expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
    ...overrides,
  }
}

describe('sessionStore', () => {
  let server: FakeServer

  beforeEach(() => {
    setActivePinia(createPinia())
    window.sessionStorage.clear()
    server = new FakeServer()
    server.install()
  })

  afterEach(() => {
    setSessionToken(null)
    setUnauthorizedHandler(null)
  })

  it('signsInAsDemoClientAndKeepsSessionInTabStorage', async () => {
    server.on('POST', /^\/sessions$/, ok(session(), 201))
    server.on('GET', /^\/chats$/, ok({ items: [] }))
    const store = useSessionStore()

    await store.signIn(2000000020)

    expect(server.sent('POST', /^\/sessions$/)[0]?.body).toEqual({ clientId: 2000000020 })
    expect(store.isAuthenticated).toBe(true)
    expect(JSON.parse(window.sessionStorage.getItem(STORAGE_KEY) ?? '{}')).toEqual(session({ expiresAt: store.session?.expiresAt }))
    await apiRequest('GET', '/chats')
    expect(server.sent('GET', /^\/chats$/)[0]?.headers.get('Authorization')).toBe('Bearer token-20')
  })

  it('restoresUnexpiredSessionAndDropsExpiredOne', () => {
    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session()))
    const store = useSessionStore()
    store.restore()
    expect(store.session?.clientId).toBe(2000000020)

    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session({ expiresAt: '2000-01-01T00:00:00Z' })))
    store.restore()
    expect(store.session).toBeNull()
    expect(window.sessionStorage.getItem(STORAGE_KEY)).toBeNull()
  })

  it('showsReadableSignInError', async () => {
    server.on('POST', /^\/sessions$/, gatewayPage(502))
    const store = useSessionStore()

    await store.signIn(2000000020)

    expect(store.signInError).toBe(ru.errors.GATEWAY_UNAVAILABLE)
    expect(store.isAuthenticated).toBe(false)
  })

  it('signsOutWhenFacadeRejectsToken', async () => {
    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session()))
    server.on('GET', /^\/chats$/, problem(401, 'UNAUTHORIZED', 'Сессия истекла. Войдите снова.'))
    const store = useSessionStore()
    store.restore()

    await apiRequest('GET', '/chats').catch(() => undefined)

    expect(store.isAuthenticated).toBe(false)
    expect(store.expired).toBe(true)
    expect(window.sessionStorage.getItem(STORAGE_KEY)).toBeNull()
  })

  it('freesClientOnSignOutWithTheSessionToken', async () => {
    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session()))
    server.on('DELETE', /^\/sessions\/current$/, noContent())
    const store = useSessionStore()
    store.restore()

    await store.signOut()

    const sent = server.sent('DELETE', /^\/sessions\/current$/)
    expect(sent).toHaveLength(1)
    expect(sent[0]?.headers.get('Authorization')).toBe('Bearer token-20')
    expect(store.isAuthenticated).toBe(false)
    expect(window.sessionStorage.getItem(STORAGE_KEY)).toBeNull()
  })

  it('signsOutEvenWhenFacadeIsUnreachable', async () => {
    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session()))
    server.on('DELETE', /^\/sessions\/current$/, gatewayPage(502))
    const store = useSessionStore()
    store.restore()

    await store.signOut()

    expect(store.isAuthenticated).toBe(false)
  })

  it('reloadsClientsWhenChosenClientIsBusy', async () => {
    const busyText = 'С этим клиентом сейчас работает другой участник. Выберите другого клиента из списка.'
    server.on('POST', /^\/sessions$/, problem(409, 'CLIENT_BUSY', busyText))
    server.on('GET', /^\/demo\/clients$/, ok({ items: [] }))
    const store = useSessionStore()

    await store.signIn(2000000020)
    await vi.waitFor(() => expect(server.sent('GET', /^\/demo\/clients$/)).toHaveLength(1))

    expect(store.signInError).toBe(busyText)
    expect(store.isAuthenticated).toBe(false)
  })
})
