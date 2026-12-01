import { createRouter, createWebHistory, type Router } from 'vue-router'

import { useSessionStore } from '@/features/session/store/sessionStore'

export const ROUTE = {
  login: 'login',
  chat: 'chat',
  audit: 'audit',
  models: 'models',
} as const

export function createAppRouter(): Router {
  const router = createRouter({
    history: createWebHistory(),
    routes: [
      {
        path: '/login',
        name: ROUTE.login,
        component: () => import('@/features/session/components/LoginView.vue'),
        meta: { public: true },
      },
      {
        path: '/',
        component: () => import('./AppLayout.vue'),
        children: [
          {
            path: '',
            name: ROUTE.chat,
            component: () => import('@/features/chat/components/ChatView.vue'),
          },
          {
            path: 'audit',
            name: ROUTE.audit,
            component: () => import('@/features/audit/components/AuditView.vue'),
          },
          {
            path: 'models',
            name: ROUTE.models,
            component: () => import('@/features/models/components/ModelsView.vue'),
          },
        ],
      },
      { path: '/:pathMatch(.*)*', redirect: { name: ROUTE.chat } },
    ],
  })

  router.beforeEach((to) => {
    const authenticated = useSessionStore().isAuthenticated
    if (to.meta.public !== true && !authenticated) {
      return { name: ROUTE.login }
    }
    if (to.name === ROUTE.login && authenticated) {
      return { name: ROUTE.chat }
    }
    return true
  })

  return router
}
