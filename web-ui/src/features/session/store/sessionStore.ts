import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { ApiError, describeError, setSessionToken, setUnauthorizedHandler } from '@/shared/api/http'
import type { DemoClient, Session } from '@/shared/api/types'

import { closeSession, createSession, fetchDemoClients } from '../api/sessionApi'

const STORAGE_KEY = 'bank-agent.session'
const CLIENT_BUSY = 'CLIENT_BUSY'
/** The host owns the token's lifetime; the facade answers 401 when it ends. */
const HOST_SESSION_EXPIRES_AT = '9999-12-31T23:59:59Z'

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

  function setSession(next: Session | null, persist = true): void {
    session.value = next
    setSessionToken(next?.token ?? null)
    if (next === null) {
      window.sessionStorage.removeItem(STORAGE_KEY)
    } else if (persist) {
      window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    }
  }

  /**
   * Restores the session of this browser tab and starts reacting to rejected tokens. An embedded
   * module takes its session from the host only, so it does not read a stored demo session.
   */
  function restore(fromStorage = true): void {
    setSession(fromStorage ? readStoredSession() : null)
    setUnauthorizedHandler(() => {
      expired.value = true
      setSession(null)
    })
  }

  /**
   * Uses the token the embedding host issued. The client is unknown to the module, so the session
   * carries no name, and it is not stored: the host passes the token again on every start.
   */
  function startHostSession(token: string): void {
    setSession({ token, clientId: 0, userId: 0, clientName: '', expiresAt: HOST_SESSION_EXPIRES_AT }, false)
    expired.value = false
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
      if (error instanceof ApiError && error.code === CLIENT_BUSY) {
        void loadClients()
      }
    } finally {
      signingInClientId.value = null
    }
  }

  /** Frees the client for the next person; the session ends here even if the facade cannot be reached. */
  async function signOut(): Promise<void> {
    const closing = closeSession()
    setSession(null)
    // Without the facade the client is freed anyway once the session stays idle past its timeout.
    await closing.catch(() => undefined)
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
    startHostSession,
    loadClients,
    signIn,
    signOut,
  }
})
