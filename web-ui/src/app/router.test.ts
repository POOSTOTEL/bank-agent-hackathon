import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it } from 'vitest'

import { useSessionStore } from '@/features/session/store/sessionStore'
import { ru } from '@/shared/i18n/ru'

import { createAppRouter, ROUTE } from './router'

const STORAGE_KEY = 'bank-agent.session'

function signedInSession(): string {
  return JSON.stringify({
    token: 'token-20',
    clientId: 2000000020,
    userId: 1000000020,
    clientName: 'ИП Демо',
    expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
  })
}

describe('router', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    window.sessionStorage.clear()
  })

  it('moduleRedirectsToClientPickerWithoutSession', async () => {
    const router = createAppRouter()

    await router.push('/app')

    expect(router.currentRoute.value.name).toBe(ROUTE.clients)
    expect(router.currentRoute.value.path).toBe('/app/clients')
  })

  it('landingIsPublicAndModuleOpensWithSession', async () => {
    window.sessionStorage.setItem(STORAGE_KEY, signedInSession())
    useSessionStore().restore()
    const router = createAppRouter()

    await router.push('/')
    expect(router.currentRoute.value.name).toBe(ROUTE.landing)
    await router.push('/app')
    expect(router.currentRoute.value.name).toBe(ROUTE.module)
  })

  it('landingLinksToClientAppAndAdminPanel', async () => {
    const { default: LandingView } = await import('@/features/entry/components/LandingView.vue')
    const { mount, RouterLinkStub } = await import('@vue/test-utils')

    const view = mount(LandingView, { global: { stubs: { RouterLink: RouterLinkStub } } })

    const clientCard = view.findComponent(RouterLinkStub)
    expect(clientCard.props('to')).toEqual({ name: ROUTE.clients })
    expect(clientCard.text()).toContain(ru.landing.clientApp.title)
    const admin = view.get('a[href="/admin/"]')
    expect(admin.text()).toContain(ru.landing.adminPanel.title)
    expect(view.text()).toContain('Все данные синтетические')
  })
})
