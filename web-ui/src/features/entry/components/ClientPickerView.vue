<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import { ROUTE } from '@/app/router'
import type { ClientType } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { useSessionStore } from '@/features/session/store/sessionStore'

const store = useSessionStore()
const router = useRouter()

onMounted(() => {
  void store.loadClients()
})

async function pick(clientId: number): Promise<void> {
  await store.signIn(clientId)
  if (store.isAuthenticated) {
    await router.push({ name: ROUTE.module })
  }
}

function clientTypeLabel(type: ClientType | null): string {
  return type === null ? ru.login.clientTypeUnknown : ru.login.clientType[type]
}
</script>

<template>
  <main class="login">
    <div class="login__card">
      <h1 class="login__title">{{ ru.login.title }}</h1>
      <p class="login__hint">{{ ru.login.hint }}</p>

      <InlineNotice v-if="store.expired" tone="warning">{{ ru.login.sessionExpired }}</InlineNotice>
      <InlineNotice v-if="store.signInError !== null">{{ store.signInError }}</InlineNotice>

      <p v-if="store.clientsLoading" class="login__status" role="status">{{ ru.common.loading }}</p>
      <InlineNotice
        v-else-if="store.clientsError !== null"
        retryable
        @retry="store.loadClients()"
      >
        {{ store.clientsError }}
      </InlineNotice>
      <p v-else-if="store.clients.length === 0" class="login__status">{{ ru.login.noClients }}</p>

      <ul v-else class="login__clients" :aria-label="ru.login.clientListLabel">
        <li v-for="client in store.clients" :key="client.clientId">
          <button
            type="button"
            class="client"
            :disabled="store.signingInClientId !== null || client.busy"
            :aria-busy="store.signingInClientId === client.clientId"
            data-test="client"
            @click="pick(client.clientId)"
          >
            <span class="client__name">{{ client.name }}</span>
            <span class="client__meta">
              {{ clientTypeLabel(client.type) }} · {{ ru.login.unp }} {{ client.unp }} ·
              {{ ru.login.accounts(client.accountCount) }}
            </span>
            <span v-if="client.busy" class="client__busy" data-test="client-busy">{{ ru.login.busy }}</span>
          </button>
        </li>
      </ul>
    </div>
  </main>
</template>

<style scoped>
.login {
  display: flex;
  justify-content: center;
  min-height: 100%;
  padding: var(--space-4);
}

.login__card {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  width: 100%;
  max-width: 560px;
  margin: auto 0;
  padding: var(--space-5);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-raised);
}

.login__title {
  font-size: var(--font-size-xl);
  line-height: var(--line-height-tight);
}

.login__hint,
.login__status {
  color: var(--color-text-muted);
}

.login__clients {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.client {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  text-align: left;
  cursor: pointer;
}

.client:hover:not(:disabled) {
  border-color: var(--color-accent);
  background: var(--color-accent-soft);
}

.client:disabled {
  opacity: 0.6;
  cursor: progress;
}

.client:disabled:not([aria-busy='true']) {
  cursor: not-allowed;
}

.client__name {
  font-weight: var(--font-weight-medium);
}

.client__meta {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.client__busy {
  font-size: var(--font-size-sm);
  color: var(--color-warning);
}

@media (min-width: 768px) {
  .login__card {
    padding: var(--space-6);
  }

  .login__title {
    font-size: var(--font-size-xxl);
  }
}
</style>
