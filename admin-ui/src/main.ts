import '@/shared/styles/tokens.css'
import '@/shared/styles/base.css'

import { createPinia } from 'pinia'
import { createApp } from 'vue'

import App from '@/app/App.vue'
import { createAdminRouter } from '@/app/router'

createApp(App).use(createPinia()).use(createAdminRouter()).mount('#app')
