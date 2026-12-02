import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import { setSessionToken, setUnauthorizedHandler } from '@/shared/api/http'
import type { DemoClient } from '@/shared/api/types'
import { FakeServer, ok } from '@/test/fakeServer'

import ClientPickerView from './ClientPickerView.vue'

function client(clientId: number, name: string, busy: boolean): DemoClient {
  return { clientId, name, unp: '791006979', type: 'SOLE_PROPRIETOR', accountCount: 2, busy }
}

describe('ClientPickerView', () => {
  let server: FakeServer

  beforeEach(() => {
    setActivePinia(createPinia())
    window.sessionStorage.clear()
    server = new FakeServer()
    server.install()
    server.on(
      'GET',
      /^\/demo\/clients$/,
      ok({ items: [client(1, 'ИП Свободный', false), client(2, 'ИП Занятый', true)] }),
    )
  })

  afterEach(() => {
    setSessionToken(null)
    setUnauthorizedHandler(null)
  })

  async function mountPicker() {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/app', name: 'module', component: { template: '<div />' } },
        { path: '/app/clients', name: 'clients', component: ClientPickerView },
      ],
    })
    await router.push('/app/clients')
    const view = mount(ClientPickerView, { global: { plugins: [router] } })
    await flushPromises()
    return { view, router }
  }

  it('pickerDisablesBusyClients', async () => {
    const { view } = await mountPicker()

    const buttons = view.findAll('[data-test="client"]')
    expect(buttons.map((button) => button.attributes('disabled') !== undefined)).toEqual([false, true])
    expect(view.findAll('[data-test="client-busy"]')).toHaveLength(1)
  })

  it('pickingClientOpensModule', async () => {
    server.on(
      'POST',
      /^\/sessions$/,
      ok(
        {
          token: 'token-1',
          clientId: 1,
          userId: 10,
          clientName: 'ИП Свободный',
          expiresAt: new Date(Date.now() + 3_600_000).toISOString(),
        },
        201,
      ),
    )
    const { view, router } = await mountPicker()

    await view.findAll('[data-test="client"]')[0]?.trigger('click')
    await flushPromises()

    expect(server.sent('POST', /^\/sessions$/)[0]?.body).toEqual({ clientId: 1 })
    expect(router.currentRoute.value.name).toBe('module')
  })
})
