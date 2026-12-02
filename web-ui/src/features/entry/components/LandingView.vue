<script setup lang="ts">
import { RouterLink } from 'vue-router'

import { ROUTE } from '@/app/router'
import { ru } from '@/shared/i18n/ru'
import IconAccounts from '@/shared/ui/icons/IconAccounts.vue'
import IconHistory from '@/shared/ui/icons/IconHistory.vue'
import IconSpark from '@/shared/ui/icons/IconSpark.vue'
</script>

<template>
  <main class="landing">
    <div class="landing__inner">
      <span class="landing__badge" aria-hidden="true"><IconSpark /></span>
      <h1 class="landing__title">{{ ru.common.productName }}</h1>
      <p class="landing__hint">{{ ru.landing.syntheticData }}</p>
      <div class="landing__cards">
        <RouterLink :to="{ name: ROUTE.clients }" class="card" data-test="landing-client-app">
          <span class="card__icon" aria-hidden="true"><IconAccounts /></span>
          <span class="card__title">{{ ru.landing.clientApp.title }}</span>
          <span class="card__text">{{ ru.landing.clientApp.description }}</span>
        </RouterLink>
        <a href="/admin/" class="card" data-test="landing-admin-panel">
          <span class="card__icon" aria-hidden="true"><IconHistory /></span>
          <span class="card__title">{{ ru.landing.adminPanel.title }}</span>
          <span class="card__text">{{ ru.landing.adminPanel.description }}</span>
        </a>
      </div>
    </div>
  </main>
</template>

<style scoped>
.landing {
  display: flex;
  justify-content: center;
  min-height: 100dvh;
  padding: var(--space-4);
  padding-bottom: max(var(--space-4), env(safe-area-inset-bottom));
}

.landing__inner {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  width: 100%;
  max-width: var(--size-module);
  margin: auto 0;
}

.landing__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: calc(var(--size-touch) + var(--space-3));
  height: calc(var(--size-touch) + var(--space-3));
  border-radius: var(--radius-lg);
  background: var(--gradient-accent);
  color: var(--color-user-bubble-text);
}

.landing__title {
  font-size: var(--font-size-xxl);
  line-height: var(--line-height-tight);
}

.landing__hint {
  color: var(--color-text-muted);
}

.landing__cards {
  display: grid;
  gap: var(--space-3);
  margin-top: var(--space-3);
}

.card {
  display: grid;
  grid-template-columns: auto 1fr;
  column-gap: var(--space-3);
  row-gap: var(--space-1);
  align-items: center;
  min-height: var(--size-touch);
  padding: var(--space-5) var(--space-4);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
  color: inherit;
  text-decoration: none;
  transition: background-color var(--duration-fast);
}

.card:hover {
  background: var(--color-accent-soft);
}

.card__icon {
  display: inline-flex;
  grid-row: span 2;
  align-items: center;
  justify-content: center;
  width: var(--size-touch);
  height: var(--size-touch);
  border-radius: var(--radius-md);
  background: var(--color-accent-soft);
  color: var(--color-accent-text);
}

.card__title {
  font-size: var(--font-size-lg);
  font-weight: var(--font-weight-bold);
}

.card__text {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}
</style>
