import { FakeFacade, FakeGatewayFailure, FakeProblem } from './fakeFacade'

const API_PREFIX = '/api/v1'
const TOKEN_PREFIX = 'Bearer fake-'
const AGENT_DELAY_MS = 900
const DEFAULT_DELAY_MS = 150
const HTTP_NO_CONTENT = 204
const VOICE_TRANSCRIPT = 'Какие у меня счета и сколько на них денег?'

interface FakeRequest {
  method: string
  path: string
  query: URLSearchParams
  body: Record<string, unknown>
  clientId: number | null
}

interface FakeResult {
  status: number
  body: unknown
}

type Handler = (request: FakeRequest, params: string[]) => FakeResult

function requireClient(request: FakeRequest): number {
  if (request.clientId === null) {
    throw new FakeProblem(401, 'UNAUTHORIZED', 'Сессия недействительна. Войдите снова.')
  }
  return request.clientId
}

function ok(body: unknown, status = 200): FakeResult {
  return { status, body }
}

function routes(facade: FakeFacade): [string, RegExp, Handler][] {
  return [
    ['GET', /^\/demo\/clients$/, () => ok(facade.listClients())],
    ['POST', /^\/sessions$/, (request) => ok(facade.createSession(Number(request.body.clientId)), 201)],
    ['DELETE', /^\/sessions\/current$/, () => ({ status: HTTP_NO_CONTENT, body: null })],
    ['GET', /^\/chats$/, (request) => ok(facade.listChats(requireClient(request)))],
    ['POST', /^\/chats$/, (request) => ok(facade.createChat(requireClient(request), null), 201)],
    [
      'GET',
      /^\/chats\/([^/]+)\/messages$/,
      (request, [chatId = '']) => {
        const limit = request.query.get('limit')
        return ok(
          facade.listMessages(
            requireClient(request),
            chatId,
            request.query.get('before'),
            limit === null ? null : Number(limit),
          ),
        )
      },
    ],
    [
      'POST',
      /^\/chats\/([^/]+)\/messages$/,
      (request, [chatId = '']) => {
        const profile =
          typeof request.body.modelProfile === 'string' ? request.body.modelProfile : null
        return ok(
          facade.sendMessage(
            requireClient(request),
            chatId,
            String(request.body.text),
            'TEXT',
            profile,
          ),
        )
      },
    ],
    [
      'POST',
      /^\/chats\/([^/]+)\/voice$/,
      (request, [chatId = '']) => {
        const exchange = facade.sendMessage(
          requireClient(request),
          chatId,
          VOICE_TRANSCRIPT,
          'VOICE',
          request.query.get('modelProfile'),
        )
        return ok({ transcript: VOICE_TRANSCRIPT, ...exchange })
      },
    ],
    [
      'GET',
      /^\/payment-intents\/([^/]+)$/,
      (request, [intentId = '']) => ok(facade.getIntent(requireClient(request), intentId)),
    ],
    [
      'POST',
      /^\/payment-intents\/([^/]+)\/confirm$/,
      (request, [intentId = '']) =>
        ok(
          facade.confirmIntent(
            requireClient(request),
            intentId,
            String(request.body.otp),
            String(request.body.requisitesHash),
          ),
        ),
    ],
    [
      'POST',
      /^\/payment-intents\/([^/]+)\/cancel$/,
      (request, [intentId = '']) => ok(facade.cancelIntent(requireClient(request), intentId)),
    ],
    ['GET', /^\/overview$/, (request) => ok(facade.overview(requireClient(request)))],
    [
      'GET',
      /^\/audit\/events$/,
      (request) => ok(facade.listAudit(requireClient(request), request.query)),
    ],
    ['GET', /^\/models$/, () => ok(facade.listModels())],
    ['GET', /^\/evals$/, () => ok(facade.listEvalRuns())],
    [
      'POST',
      /^\/evals$/,
      (request) => {
        const profiles = Array.isArray(request.body.profiles)
          ? request.body.profiles.map(String)
          : []
        return ok(facade.startEvalRun(profiles), 202)
      },
    ],
    ['GET', /^\/evals\/([^/]+)$/, (_request, [runId = '']) => ok(facade.getEvalRun(runId))],
  ]
}

function json(status: number, body: unknown, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

function respond(facade: FakeFacade, request: FakeRequest): Response {
  try {
    for (const [method, pattern, handler] of routes(facade)) {
      const match = request.method === method ? pattern.exec(request.path) : null
      if (match !== null) {
        const result = handler(request, match.slice(1).map(decodeURIComponent))
        return result.status === HTTP_NO_CONTENT
          ? new Response(null, { status: HTTP_NO_CONTENT })
          : json(result.status, result.body)
      }
    }
    throw new FakeProblem(404, 'NOT_FOUND', 'Такого метода нет.')
  } catch (error) {
    if (error instanceof FakeProblem) {
      return json(error.problem.status, error.problem, 'application/problem+json')
    }
    if (error instanceof FakeGatewayFailure) {
      return new Response('<html><body><h1>502 Bad Gateway</h1></body></html>', {
        status: 502,
        headers: { 'Content-Type': 'text/html' },
      })
    }
    throw error
  }
}

function parseBody(body: BodyInit | null | undefined): Record<string, unknown> {
  if (typeof body !== 'string') {
    return {}
  }
  const parsed: unknown = JSON.parse(body)
  return typeof parsed === 'object' && parsed !== null ? (parsed as Record<string, unknown>) : {}
}

function requestUrl(input: RequestInfo | URL): URL {
  const raw = typeof input === 'string' || input instanceof URL ? input : input.url
  return new URL(raw, window.location.origin)
}

/**
 * Replaces `fetch` for the API prefix with an in-memory facade that follows facade.yaml.
 * Development only: enabled by `VITE_FAKE_FACADE=true`.
 */
export function installFakeFacade(): void {
  const facade = new FakeFacade()
  const realFetch = window.fetch.bind(window)

  window.fetch = async (input: RequestInfo | URL, init?: RequestInit): Promise<Response> => {
    const url = requestUrl(input)
    if (!url.pathname.startsWith(API_PREFIX)) {
      return realFetch(input, init)
    }
    const authorization = new Headers(init?.headers).get('Authorization') ?? ''
    const request: FakeRequest = {
      method: init?.method ?? 'GET',
      path: url.pathname.slice(API_PREFIX.length),
      query: url.searchParams,
      body: parseBody(init?.body),
      clientId: authorization.startsWith(TOKEN_PREFIX)
        ? Number(authorization.slice(TOKEN_PREFIX.length))
        : null,
    }
    const talksToAgent = request.method === 'POST' && /\/(messages|voice)$/.test(request.path)
    const delay = talksToAgent ? AGENT_DELAY_MS : DEFAULT_DELAY_MS
    await new Promise((resolve) => window.setTimeout(resolve, delay))
    return respond(facade, request)
  }
}
