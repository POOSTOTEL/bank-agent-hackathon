<script setup lang="ts">
import { RouterView } from 'vue-router'

import { useSessionStore } from '@/features/session/store/sessionStore'
import { ru } from '@/shared/i18n/ru'
import { useTheme } from '@/shared/theme/theme'
import AppButton from '@/shared/ui/AppButton.vue'

const session = useSessionStore()
const { theme, toggleTheme } = useTheme()
</script>

<template>
  <div class="layout">
    <header class="layout__header">
      <div class="layout__brand">
        <span class="layout__product">{{ ru.common.productName }}</span>
        <span class="layout__client" data-test="client-name">{{ session.session?.clientName }}</span>
      </div>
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
  align-items: center;
  gap: var(--space-2);
  min-height: var(--size-header);
  padding: var(--space-1) var(--space-2) var(--space-1) var(--space-4);
  border-bottom: 1px solid var(--color-border);
  background: var(--color-surface);
}

.layout__brand {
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
  display: flex;
}

.layout__body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

@media (min-width: 768px) {
  .layout__header {
    padding: 0 var(--space-3) 0 var(--space-5);
  }

  .layout__brand {
    max-width: 22rem;
  }
}
</style>
