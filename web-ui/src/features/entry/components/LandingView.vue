<script setup lang="ts">
import { RouterLink } from 'vue-router'

import { ROUTE } from '@/app/router'
import { ru } from '@/shared/i18n/ru'
</script>

<template>
  <main class="landing">
    <div class="landing__inner">
      <h1 class="landing__title">{{ ru.common.productName }}</h1>
      <p class="landing__hint">{{ ru.landing.syntheticData }}</p>
      <div class="landing__cards">
        <RouterLink :to="{ name: ROUTE.clients }" class="card" data-test="landing-client-app">
          <span class="card__title">{{ ru.landing.clientApp.title }}</span>
          <span class="card__text">{{ ru.landing.clientApp.description }}</span>
        </RouterLink>
        <a href="/admin/" class="card" data-test="landing-admin-panel">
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
}

.landing__inner {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  width: 100%;
  max-width: 720px;
  margin: auto 0;
}

.landing__title {
  font-size: var(--font-size-xl);
  line-height: var(--line-height-tight);
}

.landing__hint {
  color: var(--color-text-muted);
}

.landing__cards {
  display: grid;
  gap: var(--space-3);
}

.card {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-height: var(--size-touch);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
  color: inherit;
  text-decoration: none;
}

.card:hover {
  border-color: var(--color-accent);
  background: var(--color-accent-soft);
}

.card__title {
  font-size: var(--font-size-lg, 1.125rem);
  font-weight: var(--font-weight-medium);
}

.card__text {
  color: var(--color-text-muted);
}

@media (min-width: 768px) {
  .landing__cards {
    grid-template-columns: 1fr 1fr;
  }

  .landing__title {
    font-size: var(--font-size-xxl);
  }
}
</style>
