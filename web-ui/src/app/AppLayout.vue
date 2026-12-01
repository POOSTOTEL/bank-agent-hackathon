<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'

import { useSessionStore } from '@/features/session/store/sessionStore'
import { ru } from '@/shared/i18n/ru'
import { useTheme } from '@/shared/theme/theme'
import AppButton from '@/shared/ui/AppButton.vue'

import { ROUTE } from './router'

const session = useSessionStore()
const { theme, toggleTheme } = useTheme()

const sections = [
  { route: ROUTE.chat, label: ru.nav.chat },
  { route: ROUTE.audit, label: ru.nav.audit },
  { route: ROUTE.models, label: ru.nav.models },
]
</script>

<template>
  <div class="layout">
    <header class="layout__header">
      <div class="layout__brand">
        <span class="layout__product">{{ ru.common.productName }}</span>
        <span class="layout__client" data-test="client-name">{{ session.session?.clientName }}</span>
      </div>
      <nav class="layout__nav" :aria-label="ru.nav.label">
        <RouterLink
          v-for="section in sections"
          :key="section.route"
          :to="{ name: section.route }"
          class="layout__link"
          exact-active-class="layout__link--active"
          :data-test="`nav-${section.route}`"
        >
          {{ section.label }}
        </RouterLink>
      </nav>
      <div class="layout__actions">
        <AppButton
          variant="ghost"
          :aria-pressed="theme === 'dark'"
          data-test="theme-toggle"
          @click="toggleTheme"
        >
          {{ theme === 'dark' ? ru.theme.switchToLight : ru.theme.switchToDark }}
        </AppButton>
        <AppButton variant="ghost" data-test="sign-out" @click="session.signOut()">
          {{ ru.common.signOut }}
        </AppButton>
      </div>
    </header>
    <div class="layout__body">
      <RouterView />
    </div>
  </div>
</template>

<style scoped>
.layout {
  display: flex;
  flex-direction: column;
  /* dvh follows the on-screen keyboard and the collapsing browser bars of a phone. */
  height: 100dvh;
}

.layout__header {
  z-index: var(--layer-header);
  display: grid;
  grid-template-columns: 1fr auto;
  grid-template-areas:
    'brand actions'
    'nav nav';
  align-items: center;
  gap: 0 var(--space-2);
  padding: var(--space-1) var(--space-2) 0 var(--space-4);
  border-bottom: 1px solid var(--color-border);
  background: var(--color-surface);
}

.layout__brand {
  grid-area: brand;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.layout__product {
  font-weight: var(--font-weight-bold);
}

.layout__client {
  overflow: hidden;
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.layout__actions {
  grid-area: actions;
  display: flex;
}

.layout__nav {
  grid-area: nav;
  display: flex;
  gap: var(--space-1);
}

.layout__link {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  min-height: var(--size-touch);
  padding: 0 var(--space-3);
  border-bottom: 3px solid transparent;
  color: var(--color-text-muted);
  font-weight: var(--font-weight-medium);
  text-decoration: none;
}

.layout__link:hover {
  color: var(--color-text);
}

.layout__link--active {
  border-bottom-color: var(--color-accent);
  color: var(--color-accent);
}

.layout__body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

@media (min-width: 768px) {
  .layout__header {
    grid-template-columns: auto 1fr auto;
    grid-template-areas: 'brand nav actions';
    gap: var(--space-5);
    min-height: var(--size-header);
    padding: 0 var(--space-3) 0 var(--space-5);
  }

  .layout__nav {
    align-self: stretch;
  }

  .layout__link {
    flex: none;
  }

  .layout__brand {
    max-width: 22rem;
  }
}
</style>
