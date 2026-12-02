import { ru } from '@/shared/i18n/ru'

import type { Problem } from './types'

const API_BASE_PATH = '/api/admin/v1'
const UI_LANGUAGE = 'ru'
const HTTP_BAD_GATEWAY = 502
const HTTP_SERVICE_UNAVAILABLE = 503
const HTTP_GATEWAY_TIMEOUT = 504

/** Codes of errors that never reached admin-facade; its own codes come from its ProblemDetail. */
export const CLIENT_ERROR_CODE = {
  network: 'NETWORK_ERROR',
  gatewayUnavailable: 'GATEWAY_UNAVAILABLE',
  gatewayTimeout: 'GATEWAY_TIMEOUT',
  unexpectedResponse: 'UNEXPECTED_RESPONSE',
} as const

/** A failed API call. `message` is always a text that can be shown to the user. */
export class ApiError extends Error {
  readonly code: string
  readonly status: number

  constructor(code: string, message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
  }
}

export type QueryParams = Record<string, string | number | undefined>

export const http = {
  get<T>(path: string, query?: QueryParams): Promise<T> {
    return request<T>('GET', path, query)
  },
  post<T>(path: string, body?: unknown): Promise<T> {
    return request<T>('POST', path, undefined, body)
  },
}

async function request<T>(method: string, path: string, query?: QueryParams, body?: unknown): Promise<T> {
  const headers = new Headers({ Accept: 'application/json', 'Accept-Language': UI_LANGUAGE })
  if (body !== undefined) {
    headers.set('Content-Type', 'application/json')
  }
  let response: Response
  try {
    response = await fetch(buildUrl(path, query), {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw clientError(CLIENT_ERROR_CODE.network, 0)
  }
  if (!response.ok) {
    throw await readError(response)
  }
  try {
    return (await response.json()) as T
  } catch {
    throw clientError(CLIENT_ERROR_CODE.unexpectedResponse, response.status)
  }
}

function buildUrl(path: string, query: QueryParams | undefined): string {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(query ?? {})) {
    if (value !== undefined && value !== '') {
      params.set(name, String(value))
    }
  }
  const queryString = params.toString()
  return `${API_BASE_PATH}${path}${queryString === '' ? '' : `?${queryString}`}`
}

/** nginx answers with its own HTML page when admin-facade is down or slow, so a non-JSON body is expected. */
async function readError(response: Response): Promise<ApiError> {
  const contentType = response.headers.get('Content-Type') ?? ''
  if (contentType.includes('json')) {
    const body: unknown = await response.json().catch(() => null)
    if (isProblem(body)) {
      return new ApiError(body.code, body.detail, response.status)
    }
  }
  return clientError(clientCodeFor(response.status), response.status)
}

function isProblem(body: unknown): body is Problem {
  if (typeof body !== 'object' || body === null) {
    return false
  }
  const candidate = body as Record<string, unknown>
  return (
    typeof candidate.code === 'string' &&
    typeof candidate.detail === 'string' &&
    candidate.detail.trim() !== ''
  )
}

function clientCodeFor(status: number): keyof typeof ru.errors {
  if (status === HTTP_GATEWAY_TIMEOUT) {
    return CLIENT_ERROR_CODE.gatewayTimeout
  }
  if (status === HTTP_BAD_GATEWAY || status === HTTP_SERVICE_UNAVAILABLE) {
    return CLIENT_ERROR_CODE.gatewayUnavailable
  }
  return CLIENT_ERROR_CODE.unexpectedResponse
}

function clientError(code: keyof typeof ru.errors, status: number): ApiError {
  return new ApiError(code, ru.errors[code], status)
}

/** Text for the user for anything thrown by an API call. */
export function describeError(error: unknown): string {
  return error instanceof ApiError ? error.message : ru.errors.UNEXPECTED_RESPONSE
}
