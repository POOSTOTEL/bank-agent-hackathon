import { onBeforeUnmount, ref, type Ref } from 'vue'

const TICK_INTERVAL_MS = 1000

/** Current time in epoch milliseconds, refreshed every second while the component is mounted. */
export function useNow(): Ref<number> {
  const now = ref(Date.now())
  const timer = window.setInterval(() => {
    now.value = Date.now()
  }, TICK_INTERVAL_MS)
  onBeforeUnmount(() => window.clearInterval(timer))
  return now
}
