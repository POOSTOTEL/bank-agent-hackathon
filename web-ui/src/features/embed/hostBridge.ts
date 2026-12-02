export type HostTheme = 'light' | 'dark'

export interface HostInit {
  type: 'host.init'
  token: string
  theme: HostTheme
  locale: 'ru'
  safeArea: { top: number; bottom: number }
}

export type NavigateTarget = 'documents' | 'payments'

export interface HostBridge {
  /** Registers the handler for a valid `host.init`; messages that fail validation never reach it. */
  onInit(handler: (init: HostInit) => void): void
  ready(): void
  close(): void
  navigate(target: NavigateTarget, documentId?: string): void
  dispose(): void
}

type ModuleMessage =
  | { type: 'module.ready' }
  | { type: 'module.close' }
  | { type: 'module.navigate'; target: NavigateTarget; documentId?: string }

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

function parseInit(data: unknown): HostInit | null {
  if (!isRecord(data) || data.type !== 'host.init') {
    return null
  }
  const { token, theme, locale, safeArea } = data
  if (typeof token !== 'string' || token.trim() === '') {
    return null
  }
  if ((theme !== 'light' && theme !== 'dark') || locale !== 'ru') {
    return null
  }
  if (
    !isRecord(safeArea) ||
    !Number.isFinite(safeArea.top) ||
    !Number.isFinite(safeArea.bottom)
  ) {
    return null
  }
  return {
    type: 'host.init',
    token,
    theme,
    locale,
    safeArea: { top: safeArea.top as number, bottom: safeArea.bottom as number },
  }
}

/**
 * Talks to the host app that embeds the module. Only messages from `target` (the host window) whose
 * origin is listed are accepted; outgoing messages go to the listed origins only, never to `*`.
 */
export function createHostBridge(allowedOrigins: string[], target: Window): HostBridge {
  let initHandler: ((init: HostInit) => void) | null = null

  function receive(event: MessageEvent): void {
    if (event.source !== target || !allowedOrigins.includes(event.origin)) {
      return
    }
    const init = parseInit(event.data)
    if (init !== null) {
      initHandler?.(init)
    }
  }

  function send(message: ModuleMessage): void {
    for (const origin of allowedOrigins) {
      target.postMessage(message, origin)
    }
  }

  window.addEventListener('message', receive)

  return {
    onInit(handler) {
      initHandler = handler
    },
    ready: () => send({ type: 'module.ready' }),
    close: () => send({ type: 'module.close' }),
    navigate: (navigateTarget, documentId) =>
      send(
        documentId === undefined
          ? { type: 'module.navigate', target: navigateTarget }
          : { type: 'module.navigate', target: navigateTarget, documentId },
      ),
    dispose: () => window.removeEventListener('message', receive),
  }
}
