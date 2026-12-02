import '@/shared/styles/tokens.css'
import '@/shared/styles/base.css'

import { createPinia } from 'pinia'
import { createApp } from 'vue'

import App from '@/app/App.vue'
import { createAppRouter } from '@/app/router'
import { applySafeArea, isEmbedded, parseHostOrigins, setActiveHostBridge } from '@/features/embed/embedMode'
import { createHostBridge, type HostBridge } from '@/features/embed/hostBridge'
import { EMBEDDED_KEY } from '@/features/embed/useEmbedded'
import { useSessionStore } from '@/features/session/store/sessionStore'
import { applyTheme, initTheme } from '@/shared/theme/theme'

function startEmbedding(session: ReturnType<typeof useSessionStore>): HostBridge {
  const origins = parseHostOrigins(import.meta.env.VITE_HOST_ORIGINS, window.location.origin)
  const bridge = createHostBridge(origins, window.parent)
  bridge.onInit((init) => {
    applyTheme(init.theme)
    applySafeArea(init.safeArea, document.documentElement)
    session.startHostSession(init.token)
  })
  setActiveHostBridge(bridge)
  return bridge
}

async function bootstrap(): Promise<void> {
  // The condition is a build-time constant, so a production build does not contain the fake.
  if (import.meta.env.VITE_FAKE_FACADE === 'true') {
    const { installFakeFacade } = await import('@/fake-facade/installFakeFacade')
    installFakeFacade()
  }
  const embedded = isEmbedded(new URL(window.location.href))
  initTheme()
  const app = createApp(App)
  app.provide(EMBEDDED_KEY, embedded)
  app.use(createPinia())
  const session = useSessionStore()
  session.restore(!embedded)
  app.use(createAppRouter(embedded))
  const bridge = embedded ? startEmbedding(session) : null
  app.mount('#app')
  bridge?.ready()
}

void bootstrap()
