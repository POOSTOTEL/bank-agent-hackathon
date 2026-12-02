import {
  createRouter,
  createWebHistory,
  type RouterHistory,
  type Router,
  type RouteRecordRaw,
} from 'vue-router'

import type { ru } from '@/shared/i18n/ru'

/** Where edge serves the admin panel; must match `base` in vite.config.ts. */
export const ADMIN_BASE = '/admin/'

export const ROUTE = {
  overview: 'overview',
  journal: 'journal',
  trace: 'trace',
  models: 'models',
  dashboards: 'dashboards',
  logs: 'logs',
} as const

export type SectionKey = keyof typeof ru.sections

declare module 'vue-router' {
  interface RouteMeta {
    section: SectionKey
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    name: ROUTE.overview,
    component: () => import('@/features/health/components/OverviewView.vue'),
    meta: { section: 'overview' },
  },
  {
    path: '/journal',
    name: ROUTE.journal,
    component: () => import('@/features/journal/components/JournalView.vue'),
    meta: { section: 'journal' },
  },
  {
    path: '/turns/:turnId',
    name: ROUTE.trace,
    component: () => import('@/features/trace/components/TraceView.vue'),
    props: true,
    meta: { section: 'trace' },
  },
  {
    path: '/models',
    name: ROUTE.models,
    component: () => import('@/features/models/components/ModelsView.vue'),
    meta: { section: 'models' },
  },
  {
    path: '/dashboards',
    name: ROUTE.dashboards,
    component: () => import('@/features/grafana/components/DashboardsView.vue'),
    meta: { section: 'dashboards' },
  },
  {
    path: '/logs',
    name: ROUTE.logs,
    component: () => import('@/features/grafana/components/LogsView.vue'),
    meta: { section: 'logs' },
  },
  { path: '/:pathMatch(.*)*', redirect: { name: ROUTE.overview } },
]

export function createAdminRouter(history: RouterHistory = createWebHistory(ADMIN_BASE)): Router {
  return createRouter({ history, routes })
}
