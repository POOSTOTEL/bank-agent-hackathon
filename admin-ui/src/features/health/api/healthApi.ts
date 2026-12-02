import { http } from '@/shared/api/http'
import type { ServiceHealth } from '@/shared/api/types'

export function getServicesHealth(): Promise<ServiceHealth[]> {
  return http.get<ServiceHealth[]>('/services/health')
}
