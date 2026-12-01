import { apiRequest } from '@/shared/api/http'
import type { AuditEventPage, AuditEventQuery } from '@/shared/api/types'

/** A page of the client's audit journal, from new events to old ones. */
export function listAuditEvents(query: AuditEventQuery): Promise<AuditEventPage> {
  return apiRequest<AuditEventPage>('GET', '/audit/events', { query: { ...query } })
}
