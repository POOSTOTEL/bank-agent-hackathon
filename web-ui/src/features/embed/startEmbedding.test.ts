import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'

import ChatView from '@/features/chat/components/ChatView.vue'
import { useSessionStore } from '@/features/session/store/sessionStore'

import { setActiveHostBridge } from './embedMode'
import { startEmbedding } from './startEmbedding'

const HOST_ORIGIN = 'https://bank.example'

describe('startEmbedding', () => {
  let postMessage: ReturnType<typeof vi.fn>
  let host: Window
  let session: ReturnType<typeof useSessionStore>
  const root = document.documentElement

  function start(search = '', onMount: () => void = () => undefined): void {
    startEmbedding(
      {
        url: new URL(`https://module.example/app/?embed=1${search}`),
        host,
        ownOrigin: 'https://module.example',
        configuredOrigins: HOST_ORIGIN,
        session,
        root,
      },
      onMount,
    )
  }

  function deliverInit(): void {
    window.dispatchEvent(
      new MessageEvent('message', {
        origin: HOST_ORIGIN,
        source: host,
        data: {
          type: 'host.init',
          token: 'host-token',
          theme: 'dark',
          locale: 'ru',
          safeArea: { top: 44, bottom: 34 },
        },
      }),
    )
  }

  beforeEach(() => {
    setActivePinia(createPinia())
    postMessage = vi.fn()
    host = { postMessage } as unknown as Window
    session = useSessionStore()
    session.restore(false)
    root.removeAttribute('style')
    delete root.dataset.theme
  })

  afterEach(() => setActiveHostBridge(null))

  it('sendsReadyOnceMounted', () => {
    const order: string[] = []
    postMessage.mockImplementation(() => order.push('ready'))

    start('', () => order.push('mount'))

    expect(order).toEqual(['mount', 'ready'])
    expect(postMessage).toHaveBeenCalledWith({ type: 'module.ready' }, HOST_ORIGIN)
  })

  it('appliesUrlThemeBeforeInit', () => {
    start('&theme=dark')

    expect(root.dataset.theme).toBe('dark')
  })

  it('appliesInitThemeSafeAreaAndToken', () => {
    start('&theme=light')

    deliverInit()

    expect(root.dataset.theme).toBe('dark')
    expect(root.style.getPropertyValue('--safe-area-top')).toBe('44px')
    expect(root.style.getPropertyValue('--safe-area-bottom')).toBe('34px')
    expect(session.session?.token).toBe('host-token')
  })

  it('sendsReadyAgainWhenSessionEnds', async () => {
    start()
    deliverInit()
    await nextTick()
    postMessage.mockClear()

    session.session = null
    await nextTick()

    expect(postMessage).toHaveBeenCalledWith({ type: 'module.ready' }, HOST_ORIGIN)
  })

  it('closeButtonPostsModuleCloseWhenEmbedded', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
    start()
    deliverInit()
    postMessage.mockClear()
    const view = mount(ChatView, {
      global: {
        stubs: {
          MessageFeed: true,
          ChatComposer: true,
          ChatList: true,
          AccountsSheet: true,
          OtpDialog: true,
          BottomSheet: true,
        },
      },
    })

    await view.get('[data-test="module-close"]').trigger('click')

    expect(postMessage).toHaveBeenCalledWith({ type: 'module.close' }, HOST_ORIGIN)
    expect(session.session?.token).toBe('host-token')
  })
})
