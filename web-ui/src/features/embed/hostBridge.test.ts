import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { createHostBridge, type HostBridge, type HostInit } from './hostBridge'

const HOST_ORIGIN = 'https://bank.example'
const validInit: HostInit = {
  type: 'host.init',
  token: 'host-token',
  theme: 'dark',
  locale: 'ru',
  safeArea: { top: 44, bottom: 34 },
}

describe('hostBridge', () => {
  let host: Window
  let postMessage: ReturnType<typeof vi.fn>
  let bridge: HostBridge
  let received: HostInit[]

  function deliver(data: unknown, origin = HOST_ORIGIN, source: MessageEventSource | null = host): void {
    window.dispatchEvent(new MessageEvent('message', { data, origin, source }))
  }

  beforeEach(() => {
    postMessage = vi.fn()
    host = { postMessage } as unknown as Window
    bridge = createHostBridge([HOST_ORIGIN], host)
    received = []
    bridge.onInit((init) => received.push(init))
  })

  afterEach(() => bridge.dispose())

  it('acceptsInitFromAllowedOrigin', () => {
    deliver(validInit)

    expect(received).toEqual([validInit])
  })

  it('ignoresMessagesFromUnknownOrigin', () => {
    deliver(validInit, 'https://evil.example')

    expect(received).toEqual([])
  })

  it('ignoresMessagesNotSentByTheHostWindow', () => {
    deliver(validInit, HOST_ORIGIN, window)

    expect(received).toEqual([])
  })

  it('ignoresInitWithoutToken', () => {
    deliver({ ...validInit, token: '' })
    deliver({ ...validInit, token: undefined })

    expect(received).toEqual([])
  })

  it('ignoresInitWithInvalidThemeLocaleOrSafeArea', () => {
    deliver({ ...validInit, theme: 'blue' })
    deliver({ ...validInit, locale: 'en' })
    deliver({ ...validInit, safeArea: { top: 'x', bottom: 1 } })
    deliver({ type: 'other', token: 'x' })

    expect(received).toEqual([])
  })

  it('sendsLifecycleMessagesOnlyToAllowedOrigins', () => {
    bridge.ready()
    bridge.close()
    bridge.navigate('documents', 'doc-1')
    bridge.navigate('payments')

    expect(postMessage.mock.calls).toEqual([
      [{ type: 'module.ready' }, HOST_ORIGIN],
      [{ type: 'module.close' }, HOST_ORIGIN],
      [{ type: 'module.navigate', target: 'documents', documentId: 'doc-1' }, HOST_ORIGIN],
      [{ type: 'module.navigate', target: 'payments' }, HOST_ORIGIN],
    ])
  })
})
