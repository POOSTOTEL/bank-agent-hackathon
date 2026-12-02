import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { useSessionStore } from '@/features/session/store/sessionStore'
import { applyTheme } from '@/shared/theme/theme'

import {
  applySafeArea,
  exitModule,
  isEmbedded,
  parseHostOrigins,
  setActiveHostBridge,
} from './embedMode'
import { createHostBridge } from './hostBridge'
import { createAppRouter, ROUTE } from '@/app/router'

describe('embedMode', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    window.sessionStorage.clear()
  })

  afterEach(() => setActiveHostBridge(null))

  it('detectsEmbedParameter', () => {
    expect(isEmbedded(new URL('https://x/app/?embed=1'))).toBe(true)
    expect(isEmbedded(new URL('https://x/app/?embed=0'))).toBe(false)
    expect(isEmbedded(new URL('https://x/app/'))).toBe(false)
  })

  it('parsesHostOriginsAndFallsBackToOwnOrigin', () => {
    expect(parseHostOrigins(' https://a.example , https://b.example,', 'https://own')).toEqual([
      'https://a.example',
      'https://b.example',
    ])
    expect(parseHostOrigins('', 'https://own')).toEqual(['https://own'])
    expect(parseHostOrigins('*, not-a-url, https://a.example/path', 'https://own')).toEqual(['https://own'])
    expect(parseHostOrigins(undefined, 'https://own')).toEqual(['https://own'])
  })

  it('appliesThemeAndSafeAreaFromInit', () => {
    applyTheme('dark')
    applySafeArea({ top: 44, bottom: 34 }, document.documentElement)

    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(document.documentElement.style.getPropertyValue('--safe-area-top')).toBe('44px')
    expect(document.documentElement.style.getPropertyValue('--safe-area-bottom')).toBe('34px')
  })

  it('closeButtonPostsModuleCloseWhenEmbedded', () => {
    const postMessage = vi.fn()
    setActiveHostBridge(createHostBridge(['https://bank.example'], { postMessage } as unknown as Window))
    const signOut = vi.fn()

    exitModule(signOut)

    expect(postMessage).toHaveBeenCalledWith({ type: 'module.close' }, 'https://bank.example')
    expect(signOut).not.toHaveBeenCalled()
  })

  it('closeSignsOutWhenNotEmbedded', () => {
    const signOut = vi.fn()

    exitModule(signOut)

    expect(signOut).toHaveBeenCalledOnce()
  })

  it('embeddedModeSkipsLandingAndPicker', async () => {
    const router = createAppRouter(true)

    await router.push('/')
    expect(router.currentRoute.value.name).toBe(ROUTE.module)
    await router.push('/app/clients')
    expect(router.currentRoute.value.name).toBe(ROUTE.module)
  })

  it('hostSessionIsUsedAsTokenAndNotStored', () => {
    const session = useSessionStore()

    session.startHostSession('host-token')

    expect(session.session?.token).toBe('host-token')
    expect(window.sessionStorage.length).toBe(0)
  })
})
