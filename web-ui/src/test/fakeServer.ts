import { vi } from 'vitest'

/** A request the code under test sent to the facade. */
export interface RecordedRequest {
  method: string
  path: string
  query: URLSearchParams
  headers: Headers
  body: unknown
}

export interface FakeResponse {
  status: number
  body: unknown
  contentType?: string
}

type Responder = (request: RecordedRequest) => FakeResponse | Promise<FakeResponse>

interface Route {
  method: string
  path: RegExp
  responder: Responder
}

const API_PREFIX = '/api/v1'
const HTTP_NO_CONTENT = 204

/**
 * Stands in for chat-facade behind `fetch`. Routes answer in the order they were added;
 * an unknown request fails the test with a 404 that names it.
 */
export class FakeServer {
  readonly requests: RecordedRequest[] = []
  private readonly routes: Route[] = []

  on(method: string, path: RegExp, responder: Responder | FakeResponse): this {
    const respond = typeof responder === 'function' ? responder : () => responder
    this.routes.unshift({ method, path, responder: respond })
    return this
  }

  /** Requests to the given method and path, in the order they were sent. */
  sent(method: string, path: RegExp): RecordedRequest[] {
    return this.requests.filter((request) => request.method === method && path.test(request.path))
  }

  install(): void {
    vi.stubGlobal('fetch', (input: RequestInfo | URL, init?: RequestInit) => this.handle(input, init))
  }

  private async handle(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
    const url = new URL(String(input), 'http://ui.test')
    const request: RecordedRequest = {
      method: init?.method ?? 'GET',
      path: url.pathname.replace(API_PREFIX, ''),
      query: url.searchParams,
      headers: new Headers(init?.headers),
      body: typeof init?.body === 'string' ? JSON.parse(init.body) : (init?.body ?? null),
    }
    this.requests.push(request)
    const route = this.routes.find(
      (candidate) => candidate.method === request.method && candidate.path.test(request.path),
    )
    if (route === undefined) {
      return new Response(`no fake route for ${request.method} ${request.path}`, { status: 404 })
    }
    const response = await route.responder(request)
    const contentType = response.contentType ?? 'application/json'
    const text =
      response.status === HTTP_NO_CONTENT
        ? null
        : contentType.includes('json')
          ? JSON.stringify(response.body)
          : String(response.body)
    return new Response(text, { status: response.status, headers: { 'Content-Type': contentType } })
  }
}

export function ok(body: unknown, status = 200): FakeResponse {
  return { status, body }
}

export function noContent(): FakeResponse {
  return { status: HTTP_NO_CONTENT, body: null }
}

/** A ProblemDetail as the facade's common error handler writes it. */
export function problem(
  status: number,
  code: string,
  detail: string,
  extra: Record<string, unknown> = {},
): FakeResponse {
  return {
    status,
    contentType: 'application/problem+json',
    body: { type: 'about:blank', title: code, status, detail, code, retryable: false, ...extra },
  }
}

/** The HTML page nginx returns when chat-facade is down. */
export function gatewayPage(status = 502): FakeResponse {
  return {
    status,
    contentType: 'text/html',
    body: `<html><body><h1>${status} Bad Gateway</h1></body></html>`,
  }
}

/** A promise the test resolves when it wants the fake response to arrive. */
export function deferred<T>(): { promise: Promise<T>; resolve: (value: T) => void } {
  let resolve: (value: T) => void = () => undefined
  const promise = new Promise<T>((settle) => {
    resolve = settle
  })
  return { promise, resolve }
}
