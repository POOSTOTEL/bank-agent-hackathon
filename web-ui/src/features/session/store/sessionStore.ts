import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { describeError, setSessionToken, setUnauthorizedHandler } from '@/shared/api/http'
import type { DemoClient, Session } from '@/shared/api/types'

import { createSession, fetchDemoClients } from '../api/sessionApi'

const STORAGE_KEY = 'bank-agent.session'

function isSession(value: unknown): value is Session {
  if (typeof value !== 'object' || value === null) {
    return false
  }
  const candidate = value as Record<string, unknown>
  return (
    typeof candidate.token === 'string' &&
    typeof candidate.clientId === 'number' &&
    typeof candidate.userId === 'number' &&
    typeof candidate.clientName === 'string' &&
    typeof candidate.expiresAt === 'string'
  )
}

function readStoredSession(): Session | null {
  const raw = window.sessionStorage.getItem(STORAGE_KEY)
  if (raw === null) {
    return null
  }
  try {
    const parsed: unknown = JSON.parse(raw)
    if (isSession(parsed) && Date.parse(parsed.expiresAt) > Date.now()) {
      return parsed
    }
  } catch {
    // A damaged entry is the same as no session: it is removed below.
  }
  window.sessionStorage.removeItem(STORAGE_KEY)
  return null
}

export const useSessionStore = defineStore('session', () => {
  const session = ref<Session | null>(null)
  const clients = ref<DemoClient[]>([])
  const clientsLoading = ref(false)
  const clientsError = ref<string | null>(null)
  const signingInClientId = ref<number | null>(null)
  const signInError = ref<string | null>(null)
  const expired = ref(false)

  const isAuthenticated = computed(() => session.value !== null)

  function setSession(next: Session | null): void {
    session.value = next
    setSessionToken(next?.token ?? null)
    if (next === null) {
      window.sessionStorage.removeItem(STORAGE_KEY)
    } else {
      window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    }
  }

  /** Restores the session of this browser tab and starts reacting to rejected tokens. */
  function restore(): void {
    setSession(readStoredSession())
    setUnauthorizedHandler(() => {
      expired.value = true
      setSession(null)
    })
  }

  async function loadClients(): Promise<void> {
    clientsLoading.value = true
    clientsError.value = null
    try {
      clients.value = (await fetchDemoClients()).items
    } catch (error) {
      clientsError.value = describeError(error)
    } finally {
      clientsLoading.value = false
    }
  }

  async function signIn(clientId: number): Promise<void> {
    if (signingInClientId.value !== null) {
      return
    }
    signingInClientId.value = clientId
    signInError.value = null
    try {
      setSession(await createSession({ clientId }))
      expired.value = false
    } catch (error) {
      signInError.value = describeError(error)
    } finally {
      signingInClientId.value = null
    }
  }

  function signOut(): void {
    setSession(null)
  }

  return {
    session,
    clients,
    clientsLoading,
    clientsError,
    signingInClientId,
    signInError,
    expired,
    isAuthenticated,
    restore,
    loadClients,
    signIn,
    signOut,
  }
})
