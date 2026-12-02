<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'

import { ru } from '@/shared/i18n/ru'

import { ROUTE } from './router'

const NAV = [
  { name: ROUTE.overview, label: ru.sections.overview },
  { name: ROUTE.journal, label: ru.sections.journal },
  { name: ROUTE.models, label: ru.sections.models },
  { name: ROUTE.dashboards, label: ru.sections.dashboards },
  { name: ROUTE.logs, label: ru.sections.logs },
] as const
</script>

<template>
  <div class="layout">
    <header class="brand">{{ ru.appTitle }}</header>
    <nav class="nav" :aria-label="ru.navLabel">
      <RouterLink v-for="item in NAV" :key="item.name" :to="{ name: item.name }" class="nav-link">
        {{ item.label }}
      </RouterLink>
    </nav>
    <main class="content">
      <RouterView />
    </main>
  </div>
</template>

<style scoped>
.layout {
  display: grid;
  grid-template-rows: var(--size-header) 1fr auto;
  height: 100%;
}

.brand {
  display: flex;
  align-items: center;
  padding: 0 var(--space-4);
  border-bottom: 1px solid var(--color-border);
  background: var(--color-surface);
  font-weight: var(--font-weight-bold);
}

.content {
  grid-row: 2;
  overflow-y: auto;
  padding: var(--space-4);
}

/* Phone: bottom bar. */
.nav {
  grid-row: 3;
  display: flex;
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
}

.nav-link {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: var(--size-touch);
  padding: var(--space-2);
  color: var(--color-text-muted);
  font-size: var(--font-size-xs);
  text-align: center;
  text-decoration: none;
}

.nav-link.router-link-active {
  color: var(--color-accent);
  font-weight: var(--font-weight-bold);
}

/* Tablet and laptop: side navigation. */
@media (min-width: 768px) {
  .layout {
    grid-template-columns: var(--size-sidebar-admin) 1fr;
    grid-template-rows: var(--size-header) 1fr;
  }

  .brand {
    grid-column: 1 / -1;
  }

  .nav {
    grid-row: 2;
    grid-column: 1;
    flex-direction: column;
    gap: var(--space-1);
    padding: var(--space-3);
    border-top: 0;
    border-right: 1px solid var(--color-border);
  }

  .nav-link {
    flex: none;
    justify-content: flex-start;
    padding: var(--space-2) var(--space-3);
    border-radius: var(--radius-sm);
    font-size: var(--font-size-md);
    text-align: left;
  }

  .nav-link.router-link-active {
    background: var(--color-accent-soft);
  }

  .content {
    grid-row: 2;
    grid-column: 2;
    padding: var(--space-5);
  }
}
</style>
