import { defineStore } from 'pinia'
import { ref } from 'vue'

import { describeError } from '@/shared/api/http'
import type { Overview } from '@/shared/api/types'

import { fetchOverview } from '../api/overviewApi'

export const useOverviewStore = defineStore('overview', () => {
  const overview = ref<Overview | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  async function load(): Promise<void> {
    loading.value = true
    error.value = null
    try {
      overview.value = await fetchOverview()
    } catch (failure) {
      error.value = describeError(failure)
    } finally {
      loading.value = false
    }
  }

  function reset(): void {
    overview.value = null
    loading.value = false
    error.value = null
  }

  return { overview, loading, error, load, reset }
})
