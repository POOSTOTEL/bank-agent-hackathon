import type { SourceRef } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'

/**
 * One line naming where a value came from: source kind, entity, bank reference and API method.
 * `withApi: false` leaves the method out, for places where the client sees no internals.
 */
export function describeSource(source: SourceRef, { withApi = true }: { withApi?: boolean } = {}): string {
  const parts = [ru.sources.type[source.type]]
  if (source.entityId !== null) {
    parts.push(source.entityId)
  }
  if (source.reference !== null) {
    parts.push(`${ru.sources.reference} ${source.reference}`)
  }
  if (withApi && source.api !== null) {
    parts.push(source.api)
  }
  return parts.join(' · ')
}
