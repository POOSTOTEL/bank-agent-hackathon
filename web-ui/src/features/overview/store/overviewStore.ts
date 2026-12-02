import { defineStore } from 'pinia'
import { ref } from 'vue'

import { describeError } from '@/shared/api/http'
import type { Overview, PaymentStatus } from '@/shared/api/types'

import { fetchOverview } from '../api/overviewApi'

export const OVERVIEW_FOLLOW_INTERVAL_MS = 5000
/** The bank executes a signed payment within seconds; after a minute the panel waits for a manual refresh. */
export const OVERVIEW_FOLLOW_MAX_RELOADS = 12

/** Statuses after which the bank still changes the payment and the balance of its account. */
const IN_PROGRESS_STATUSES: ReadonlySet<PaymentStatus> = new Set(['ACCEPTED', 'AWAITING_SECOND_SIGNATURE'])

export const useOverviewStore = defineStore('overview', () => {
  const overview = ref<Overview | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  let followTimer: number | null = null

  async function load(): Promise<void> {
    loading.value = true
    error.value = null
    try {
      overview.value = await fetchOverview()
    } catch (failure) {
      error.value = describeError(failure)
    } finally {
      loading.value = false
    }
  }

  function isInProgress(documentId: number): boolean {
    const payment = overview.value?.recentPayments.find((candidate) => candidate.documentId === documentId)
    return payment !== undefined && IN_PROGRESS_STATUSES.has(payment.status)
  }

  /** Reloads now and then again while the bank has not finished the just signed payment. */
  async function followPayment(documentId: number): Promise<void> {
    stopFollowing()
    await load()
    scheduleFollow(documentId, OVERVIEW_FOLLOW_MAX_RELOADS)
  }

  function scheduleFollow(documentId: number, reloadsLeft: number): void {
    if (reloadsLeft === 0 || !isInProgress(documentId)) {
      return
    }
    followTimer = window.setTimeout(() => {
      followTimer = null
      void load().then(() => scheduleFollow(documentId, reloadsLeft - 1))
    }, OVERVIEW_FOLLOW_INTERVAL_MS)
  }

  function stopFollowing(): void {
    if (followTimer !== null) {
      window.clearTimeout(followTimer)
      followTimer = null
    }
  }

  function reset(): void {
    stopFollowing()
    overview.value = null
    loading.value = false
    error.value = null
  }

  return { overview, loading, error, load, followPayment, reset }
})
