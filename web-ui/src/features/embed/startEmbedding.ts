import { watch } from 'vue'

import { useSessionStore } from '@/features/session/store/sessionStore'
import { applyTheme } from '@/shared/theme/theme'

import { applySafeArea, parseHostOrigins, setActiveHostBridge } from './embedMode'
import { createHostBridge } from './hostBridge'

export interface EmbeddingOptions {
  url: URL
  host: Window
  ownOrigin: string
  configuredOrigins: string | undefined
  session: ReturnType<typeof useSessionStore>
  root: HTMLElement
}

/**
 * Connects the module to its host: the theme from the URL applies at once, `host.init` brings the
 * token, theme and safe area. `ready` is sent after `mount`, and again whenever the session ends,
 * so the host knows to send a fresh token.
 */
export function startEmbedding(options: EmbeddingOptions, mount: () => void): void {
  const { url, host, session, root } = options
  const bridge = createHostBridge(parseHostOrigins(options.configuredOrigins, options.ownOrigin), host)
  const urlTheme = url.searchParams.get('theme')
  if (urlTheme === 'light' || urlTheme === 'dark') {
    applyTheme(urlTheme)
  }
  bridge.onInit((init) => {
    applyTheme(init.theme)
    applySafeArea(init.safeArea, root)
    session.startHostSession(init.token)
  })
  setActiveHostBridge(bridge)
  watch(
    () => session.isAuthenticated,
    (authenticated) => {
      if (!authenticated) {
        bridge.ready()
      }
    },
  )
  mount()
  bridge.ready()
}
