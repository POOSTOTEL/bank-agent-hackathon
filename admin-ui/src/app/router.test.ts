import { createMemoryHistory } from 'vue-router'
import { describe, expect, it } from 'vitest'

import { ADMIN_BASE, createAdminRouter, ROUTE } from './router'

async function resolveName(path: string): Promise<string | symbol | null | undefined> {
  const router = createAdminRouter(createMemoryHistory(ADMIN_BASE))
  await router.push(path)
  return router.currentRoute.value.name
}

describe('router', () => {
  it.each([
    ['/', ROUTE.overview],
    ['/journal', ROUTE.journal],
    ['/turns/t-1', ROUTE.trace],
    ['/models', ROUTE.models],
    ['/dashboards', ROUTE.dashboards],
    ['/logs', ROUTE.logs],
  ])('routerResolvesEverySection %s', async (path, name) => {
    expect(await resolveName(path)).toBe(name)
  })

  it('unknownPathFallsBackToOverview', async () => {
    expect(await resolveName('/nope/at/all')).toBe(ROUTE.overview)
  })

  it('sectionLinksCarryAdminBase', () => {
    const router = createAdminRouter(createMemoryHistory(ADMIN_BASE))

    expect(router.resolve({ name: ROUTE.models }).href).toBe('/admin/models')
  })
})
