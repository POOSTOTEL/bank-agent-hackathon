import '@/shared/styles/tokens.css'
import '@/shared/styles/base.css'

import { createPinia } from 'pinia'
import { createApp } from 'vue'

import App from '@/app/App.vue'
import { createAppRouter } from '@/app/router'
import { isEmbedded } from '@/features/embed/embedMode'
import { startEmbedding } from '@/features/embed/startEmbedding'
import { EMBEDDED_KEY } from '@/features/embed/useEmbedded'
import { useSessionStore } from '@/features/session/store/sessionStore'
import { initTheme } from '@/shared/theme/theme'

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
  const mount = (): void => void app.mount('#app')
  if (embedded) {
    startEmbedding(
      {
        url: new URL(window.location.href),
        host: window.parent,
        ownOrigin: window.location.origin,
        configuredOrigins: import.meta.env.VITE_HOST_ORIGINS,
        session,
        root: document.documentElement,
      },
      mount,
    )
  } else {
    mount()
  }
}

void bootstrap()
