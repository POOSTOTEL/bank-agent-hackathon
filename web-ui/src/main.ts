import '@/shared/styles/tokens.css'
import '@/shared/styles/base.css'

import { createPinia } from 'pinia'
import { createApp } from 'vue'

import App from '@/app/App.vue'
import { createAppRouter } from '@/app/router'
import { useSessionStore } from '@/features/session/store/sessionStore'
import { initTheme } from '@/shared/theme/theme'

async function bootstrap(): Promise<void> {
  // The condition is a build-time constant, so a production build does not contain the fake.
  if (import.meta.env.VITE_FAKE_FACADE === 'true') {
    const { installFakeFacade } = await import('@/fake-facade/installFakeFacade')
    installFakeFacade()
  }
  initTheme()
  const app = createApp(App)
  app.use(createPinia())
  useSessionStore().restore()
  app.use(createAppRouter())
  app.mount('#app')
}

void bootstrap()
