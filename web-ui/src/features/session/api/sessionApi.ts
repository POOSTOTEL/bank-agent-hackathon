import { apiCommand, apiRequest } from '@/shared/api/http'
import type { CreateSessionRequest, DemoClientList, Session } from '@/shared/api/types'

export function fetchDemoClients(): Promise<DemoClientList> {
  return apiRequest<DemoClientList>('GET', '/demo/clients')
}

export function createSession(request: CreateSessionRequest): Promise<Session> {
  return apiRequest<Session>('POST', '/sessions', { json: request })
}

export function closeSession(): Promise<void> {
  return apiCommand('DELETE', '/sessions/current')
}
