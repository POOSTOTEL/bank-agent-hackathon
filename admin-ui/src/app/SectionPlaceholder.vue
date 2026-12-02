<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import { ru } from '@/shared/i18n/ru'

const route = useRoute()
const title = computed(() => ru.sections[route.meta.section])
</script>

<template>
  <section>
    <h1>{{ title }}</h1>
    <p class="note">{{ ru.placeholder }}</p>
  </section>
</template>

<style scoped>
.note {
  margin-top: var(--space-3);
  color: var(--color-text-muted);
}
</style>
