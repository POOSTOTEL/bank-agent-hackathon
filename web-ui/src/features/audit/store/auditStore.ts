import { defineStore } from 'pinia'
import { ref } from 'vue'

import { describeError } from '@/shared/api/http'
import type { AuditEvent, AuditEventQuery, AuditEventType } from '@/shared/api/types'

import { listAuditEvents } from '../api/auditApi'

/** Filter values as the form holds them: an empty string means "no filter". */
export interface AuditFilters {
  type: AuditEventType | ''
  chatId: string
  /** Local date and time of an `<input type="datetime-local">`. */
  from: string
  to: string
}

export const EMPTY_AUDIT_FILTERS: AuditFilters = { type: '', chatId: '', from: '', to: '' }

function toInstant(localDateTime: string): string | undefined {
  return localDateTime === '' ? undefined : new Date(localDateTime).toISOString()
}

function toQuery(filters: AuditFilters, cursor: string | undefined): AuditEventQuery {
  return {
    type: filters.type === '' ? undefined : filters.type,
    chatId: filters.chatId === '' ? undefined : filters.chatId,
    from: toInstant(filters.from),
    to: toInstant(filters.to),
    cursor,
  }
}

export const useAuditStore = defineStore('audit', () => {
  const filters = ref<AuditFilters>({ ...EMPTY_AUDIT_FILTERS })
  const events = ref<AuditEvent[]>([])
  const nextCursor = ref<string | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  // A page that answers an older filter set must not be mixed into the current list.
  let requestSequence = 0

  async function loadPage(cursor: string | undefined): Promise<void> {
    const sequence = ++requestSequence
    loading.value = true
    error.value = null
    try {
      const page = await listAuditEvents(toQuery(filters.value, cursor))
      if (sequence !== requestSequence) {
        return
      }
      events.value = cursor === undefined ? page.items : [...events.value, ...page.items]
      nextCursor.value = page.nextCursor
    } catch (failure) {
      if (sequence === requestSequence) {
        error.value = describeError(failure)
      }
    } finally {
      if (sequence === requestSequence) {
        loading.value = false
      }
    }
  }

  /** Shows the journal from its newest event for the given filters. */
  function applyFilters(next: AuditFilters): Promise<void> {
    filters.value = { ...next }
    events.value = []
    nextCursor.value = null
    return loadPage(undefined)
  }

  function loadMore(): Promise<void> {
    if (nextCursor.value === null || loading.value) {
      return Promise.resolve()
    }
    return loadPage(nextCursor.value)
  }

  /** Repeats the request that failed: the next page if some are shown, the first one otherwise. */
  function retry(): Promise<void> {
    return loadPage(nextCursor.value ?? undefined)
  }

  function reset(): void {
    requestSequence += 1
    filters.value = { ...EMPTY_AUDIT_FILTERS }
    events.value = []
    nextCursor.value = null
    loading.value = false
    error.value = null
  }

  return { filters, events, nextCursor, loading, error, applyFilters, loadMore, retry, reset }
})
