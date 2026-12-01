import { apiRequest } from '@/shared/api/http'
import type { Overview } from '@/shared/api/types'

export function fetchOverview(): Promise<Overview> {
  return apiRequest<Overview>('GET', '/overview')
}
