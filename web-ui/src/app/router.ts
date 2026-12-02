import { createRouter, createWebHistory, type Router } from 'vue-router'

import { useSessionStore } from '@/features/session/store/sessionStore'

export const ROUTE = {
  landing: 'landing',
  clients: 'clients',
  module: 'module',
} as const

const moduleRoute = {
  path: '/app',
  component: () => import('./AppLayout.vue'),
  children: [
    {
      path: '',
      name: ROUTE.module,
      component: () => import('@/features/chat/components/ChatView.vue'),
    },
  ],
}

/** Embedded, the host provides the session, so the module is the only page. */
function createEmbeddedRouter(): Router {
  return createRouter({
    history: createWebHistory(),
    routes: [moduleRoute, { path: '/:pathMatch(.*)*', redirect: { name: ROUTE.module } }],
  })
}

export function createAppRouter(embedded = false): Router {
  if (embedded) {
    return createEmbeddedRouter()
  }
  const router = createRouter({
    history: createWebHistory(),
    routes: [
      {
        path: '/',
        name: ROUTE.landing,
        component: () => import('@/features/entry/components/LandingView.vue'),
        meta: { public: true },
      },
      {
        path: '/app/clients',
        name: ROUTE.clients,
        component: () => import('@/features/entry/components/ClientPickerView.vue'),
        meta: { public: true },
      },
      moduleRoute,
      { path: '/:pathMatch(.*)*', redirect: { name: ROUTE.landing } },
    ],
  })

  router.beforeEach((to) => {
    const authenticated = useSessionStore().isAuthenticated
    if (to.meta.public !== true && !authenticated) {
      return { name: ROUTE.clients }
    }
    if (to.name === ROUTE.clients && authenticated) {
      return { name: ROUTE.module }
    }
    return true
  })

  return router
}
