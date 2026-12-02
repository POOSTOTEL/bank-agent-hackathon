<script setup lang="ts">
import { watch } from 'vue'
import { RouterView, useRouter } from 'vue-router'

import { useSessionStore } from '@/features/session/store/sessionStore'

import { clearClientData } from './clientData'
import { ROUTE } from './router'

const session = useSessionStore()
const router = useRouter()

watch(
  () => session.session?.token ?? null,
  (token) => {
    clearClientData()
    if (token === null) {
      void router.replace({ name: ROUTE.clients })
    }
  },
)
</script>

<template>
  <RouterView />
</template>
