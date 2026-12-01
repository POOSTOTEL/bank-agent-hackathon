import { apiRequest } from '@/shared/api/http'
import type { CreateSessionRequest, DemoClientList, Session } from '@/shared/api/types'

export function fetchDemoClients(): Promise<DemoClientList> {
  return apiRequest<DemoClientList>('GET', '/demo/clients')
}

export function createSession(request: CreateSessionRequest): Promise<Session> {
  return apiRequest<Session>('POST', '/sessions', { json: request })
}
