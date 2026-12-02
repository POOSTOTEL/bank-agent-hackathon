<script setup lang="ts">
import { watch } from 'vue'
import { RouterView, useRouter } from 'vue-router'

import { useSessionStore } from '@/features/session/store/sessionStore'

import { useEmbedded } from '@/features/embed/useEmbedded'

import { clearClientData } from './clientData'
import { ROUTE } from './router'

const session = useSessionStore()
const router = useRouter()
const embedded = useEmbedded()

watch(
  () => session.session?.token ?? null,
  (token) => {
    clearClientData()
    if (token === null && !embedded) {
      void router.replace({ name: ROUTE.clients })
    }
  },
)
</script>

<template>
  <RouterView />
</template>
