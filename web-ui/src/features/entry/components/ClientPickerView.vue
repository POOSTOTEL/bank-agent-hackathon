<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import { ROUTE } from '@/app/router'
import type { ClientType } from '@/shared/api/types'
import { shortClientName, withoutLegalForm } from '@/shared/format/clientName'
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

/** First letter of the name after the legal form, as on the bank's organisation switcher. */
function initial(name: string): string {
  return withoutLegalForm(name).charAt(0).toUpperCase()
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
            <span class="client__avatar" aria-hidden="true">{{ initial(client.name) }}</span>
            <span class="client__name">{{ shortClientName(client.name) }}</span>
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
  isolation: isolate;
  display: flex;
  justify-content: center;
  min-height: 100dvh;
  padding: var(--space-4);
  padding-bottom: max(var(--space-4), var(--safe-area-bottom));
}

/* The scrolling picker needs a viewport-sized background on mobile Safari. */
.login::before {
  position: fixed;
  z-index: -1;
  inset: 0;
  background: var(--gradient-page), var(--color-bg);
  pointer-events: none;
  content: '';
}

.login__card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  width: 100%;
  max-width: var(--size-module);
  margin: auto 0;
}

.login__title {
  font-size: var(--font-size-xl);
  line-height: var(--line-height-tight);
  text-align: center;
}

.login__hint,
.login__status {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
  text-align: center;
}

.login__clients {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  margin-top: var(--space-2);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
}

.login__clients > li + li {
  border-top: 1px solid var(--color-border);
}

.client {
  display: grid;
  grid-template-columns: auto 1fr;
  column-gap: var(--space-3);
  row-gap: var(--space-1);
  align-items: center;
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-3) var(--space-4);
  border: 0;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.client:hover:not(:disabled) {
  background: var(--color-accent-soft);
}

.client:disabled {
  opacity: 0.55;
  cursor: progress;
}

.client:disabled:not([aria-busy='true']) {
  cursor: not-allowed;
}

.client__avatar {
  display: inline-flex;
  grid-row: span 3;
  align-items: center;
  justify-content: center;
  width: var(--size-touch);
  height: var(--size-touch);
  border-radius: var(--radius-pill);
  background: var(--color-accent-soft);
  color: var(--color-accent-text);
  font-weight: var(--font-weight-bold);
}

.client__name {
  font-weight: var(--font-weight-bold);
}

.client__meta {
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.client__busy {
  width: fit-content;
  padding: 0 var(--space-2);
  border-radius: var(--radius-pill);
  background: var(--color-warning-soft);
  font-size: var(--font-size-xs);
  color: var(--color-warning);
}
</style>
