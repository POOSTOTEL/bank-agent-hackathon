import { ref, type Ref } from 'vue'

import type { ViewportSample } from './useVisualViewport'

const DEBUG_FLAG = 'debugViewport'
const KEPT_SAMPLES = 200

declare global {
  interface Window {
    /** Viewport samples of `?debugViewport=1`, for the Safari Web Inspector of a connected iPhone. */
    __viewportLog?: ViewportSample[]
  }
}

/** The keyboard and viewport log is on only when the page was opened with `?debugViewport=1`. */
export function isViewportDebugEnabled(url: URL): boolean {
  return url.searchParams.get(DEBUG_FLAG) === '1'
}

export interface ViewportLog {
  samples: Ref<ViewportSample[]>
  record: (sample: ViewportSample) => void
}

/** Keeps the latest samples for the on-screen overlay and `window.__viewportLog`. */
export function createViewportLog(): ViewportLog {
  const samples = ref<ViewportSample[]>([])
  const all: ViewportSample[] = []
  window.__viewportLog = all
  return {
    samples,
    record(sample) {
      all.push(sample)
      if (all.length > KEPT_SAMPLES) {
        all.shift()
      }
      samples.value = all.slice(-KEPT_SAMPLES)
    },
  }
}

/** One short line per sample: what happened, visible height and offset, layout height, document scroll. */
export function formatSample(sample: ViewportSample): string {
  const keyboard = sample.keyboardOpen ? ' kb' : ''
  return `${sample.event} h=${Math.round(sample.height)} top=${Math.round(sample.offsetTop)} layout=${sample.layoutHeight} scrollY=${Math.round(sample.scrollY)}${keyboard}`
}
