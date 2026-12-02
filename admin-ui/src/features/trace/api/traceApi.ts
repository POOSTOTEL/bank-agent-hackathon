import { http } from '@/shared/api/http'
import type { TurnTrace } from '@/shared/api/types'

export function getTurnTrace(turnId: string): Promise<TurnTrace> {
  return http.get<TurnTrace>(`/turns/${encodeURIComponent(turnId)}/trace`)
}
