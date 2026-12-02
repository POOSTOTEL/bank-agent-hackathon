import { http } from '@/shared/api/http'
import type { AuditEventPage, AuditEventQuery } from '@/shared/api/types'

/** A page of the audit journal across all clients, from new events to old ones. */
export function listAuditEvents(query: AuditEventQuery): Promise<AuditEventPage> {
  return http.get<AuditEventPage>('/audit/events', { ...query })
}
