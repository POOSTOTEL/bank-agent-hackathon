import { ref, type Ref } from 'vue'

const HEALTH_URL = '/grafana/api/health'

const available = ref<boolean | null>(null)
let checkStarted = false

/** Grafana answers its health check with JSON; without the observability profile edge serves the SPA page instead. */
async function checkGrafana(): Promise<boolean> {
  try {
    const response = await fetch(HEALTH_URL, { headers: { Accept: 'application/json' } })
    if (!response.ok) {
      return false
    }
    const body: unknown = await response.json()
    return typeof body === 'object' && body !== null && 'database' in body
  } catch {
    return false
  }
}

/** `available` is `null` until the single per-page-load check finishes. */
export function useGrafanaAvailability(): { available: Ref<boolean | null> } {
  if (!checkStarted) {
    checkStarted = true
    void checkGrafana().then((result) => {
      available.value = result
    })
  }
  return { available }
}
