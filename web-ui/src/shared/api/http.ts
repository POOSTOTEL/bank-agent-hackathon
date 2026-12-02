import { ru } from '@/shared/i18n/ru'

import type { Problem } from './types'

const API_BASE_PATH = '/api/v1'
const UI_LANGUAGE = 'ru'
const HTTP_UNAUTHORIZED = 401
const HTTP_BAD_GATEWAY = 502
const HTTP_SERVICE_UNAVAILABLE = 503
const HTTP_GATEWAY_TIMEOUT = 504

/** Codes of errors that never reached chat-facade; the facade's own codes come from its ProblemDetail. */
export const CLIENT_ERROR_CODE = {
  network: 'NETWORK_ERROR',
  gatewayUnavailable: 'GATEWAY_UNAVAILABLE',
  gatewayTimeout: 'GATEWAY_TIMEOUT',
  unexpectedResponse: 'UNEXPECTED_RESPONSE',
} as const

/** A failed API call. `problem.detail` is always a text that can be shown to the user. */
export class ApiError extends Error {
  readonly problem: Problem

  constructor(problem: Problem) {
    super(problem.detail)
    this.name = 'ApiError'
    this.problem = problem
  }

  get code(): string {
    return this.problem.code
  }

  get retryable(): boolean {
    return this.problem.retryable
  }
}

export type QueryParams = Record<string, string | number | undefined>

export interface RequestOptions {
  query?: QueryParams
  json?: unknown
  binary?: { body: Blob; contentType: string }
}

let sessionToken: string | null = null
let unauthorizedHandler: (() => void) | null = null

export function setSessionToken(token: string | null): void {
  sessionToken = token
}

/** The handler runs when the facade rejects the session token of an authenticated request. */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler
}

export async function apiRequest<T>(
  method: 'GET' | 'POST',
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const response = await send(method, path, options)
  await rejectFailure(response)
  try {
    return (await response.json()) as T
  } catch {
    throw new ApiError(clientProblem(CLIENT_ERROR_CODE.unexpectedResponse, response.status, false))
  }
}

/** A request whose success has no body, such as `204 No Content`. */
export async function apiCommand(method: 'DELETE', path: string): Promise<void> {
  await rejectFailure(await send(method, path, {}))
}

async function rejectFailure(response: Response): Promise<void> {
  if (response.ok) {
    return
  }
  const problem = await readProblem(response)
  if (response.status === HTTP_UNAUTHORIZED && sessionToken !== null) {
    unauthorizedHandler?.()
  }
  throw new ApiError(problem)
}

async function send(method: string, path: string, options: RequestOptions): Promise<Response> {
  const headers = new Headers({ Accept: 'application/json', 'Accept-Language': UI_LANGUAGE })
  if (sessionToken !== null) {
    headers.set('Authorization', `Bearer ${sessionToken}`)
  }
  let body: BodyInit | undefined
  if (options.binary !== undefined) {
    headers.set('Content-Type', options.binary.contentType)
    body = options.binary.body
  } else if (options.json !== undefined) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(options.json)
  }
  try {
    return await fetch(buildUrl(path, options.query), { method, headers, body })
  } catch {
    throw new ApiError(clientProblem(CLIENT_ERROR_CODE.network, 0, true))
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

/**
 * nginx answers with its own HTML page when chat-facade is down or slow, so a non-JSON error body
 * is expected and is replaced with a client-side problem.
 */
async function readProblem(response: Response): Promise<Problem> {
  const contentType = response.headers.get('Content-Type') ?? ''
  if (contentType.includes('json')) {
    const body: unknown = await response.json().catch(() => null)
    if (isProblem(body)) {
      return body
    }
  }
  return clientProblem(clientCodeFor(response.status), response.status, isGatewayStatus(response.status))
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

function isGatewayStatus(status: number): boolean {
  return (
    status === HTTP_BAD_GATEWAY ||
    status === HTTP_SERVICE_UNAVAILABLE ||
    status === HTTP_GATEWAY_TIMEOUT
  )
}

function clientCodeFor(status: number): keyof typeof ru.errors {
  if (status === HTTP_GATEWAY_TIMEOUT) {
    return CLIENT_ERROR_CODE.gatewayTimeout
  }
  if (isGatewayStatus(status)) {
    return CLIENT_ERROR_CODE.gatewayUnavailable
  }
  return CLIENT_ERROR_CODE.unexpectedResponse
}

function clientProblem(code: keyof typeof ru.errors, status: number, retryable: boolean): Problem {
  return {
    type: 'about:blank',
    title: code,
    status,
    detail: ru.errors[code],
    code,
    retryable,
  }
}

/** Text for the user for anything thrown by an API call. */
export function describeError(error: unknown): string {
  return error instanceof ApiError ? error.problem.detail : ru.errors.UNEXPECTED_RESPONSE
}

export function isRetryable(error: unknown): boolean {
  return error instanceof ApiError ? error.retryable : false
}
