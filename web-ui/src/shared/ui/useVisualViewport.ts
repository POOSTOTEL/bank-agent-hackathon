import { computed, onBeforeUnmount, onMounted, ref, type ComputedRef } from 'vue'

/** A visible area this much shorter than the layout means the on-screen keyboard is open. */
const KEYBOARD_MIN_HEIGHT_PX = 120
/** Safari finishes the keyboard animation and its own scrolling in steps; measure again after it. */
const SETTLE_DELAYS_MS = [100, 300, 700]

/** One measurement, for the `?debugViewport=1` log that is read on a device. */
export interface ViewportSample {
  event: string
  height: number
  offsetTop: number
  layoutHeight: number
  scrollY: number
  keyboardOpen: boolean
  time: number
}

export interface VisualViewportOptions {
  onSample?: (sample: ViewportSample) => void
}

/**
 * Size and offset of the part of the page that is actually visible. On a phone the on-screen
 * keyboard shrinks only the visual viewport (iOS Safari ignores `interactive-widget`), so a
 * full-height layout sized by it keeps the message field right above the keyboard.
 *
 * Safari reports the closing keyboard in several events and sometimes keeps a stale `offsetTop`
 * or a scrolled document once the keyboard is gone. So the offset is clamped to the layout, the
 * document is scrolled back to the top when no keyboard is open, and the values are measured again
 * after focus changes and resizes settle. Returns CSS variables for a style binding; without the
 * API the CSS fallbacks apply.
 */
export function useVisualViewport(options: VisualViewportOptions = {}): ComputedRef<Record<string, string>> {
  const height = ref<number | null>(null)
  const offsetTop = ref(0)
  const keyboardOpen = ref(false)
  let settleTimers: ReturnType<typeof setTimeout>[] = []
  let settleFrame: number | null = null

  function layoutHeight(): number {
    return document.documentElement.clientHeight || window.innerHeight
  }

  function measure(event: string): void {
    const viewport = window.visualViewport
    if (viewport === null || viewport === undefined) {
      return
    }
    const layout = layoutHeight()
    const open = layout - viewport.height >= KEYBOARD_MIN_HEIGHT_PX
    const maxOffset = Math.max(0, layout - viewport.height)
    height.value = viewport.height
    offsetTop.value = Math.min(Math.max(viewport.offsetTop, 0), maxOffset)
    keyboardOpen.value = open
    options.onSample?.({
      event,
      height: viewport.height,
      offsetTop: viewport.offsetTop,
      layoutHeight: layout,
      scrollY: window.scrollY,
      keyboardOpen: open,
      time: Date.now(),
    })
    // The shell is fixed, so the document has nothing to scroll; iOS still scrolls it to bring the
    // focused field into view and may leave it there after the keyboard closes.
    if (!open && window.scrollY !== 0) {
      window.scrollTo(0, 0)
    }
  }

  function cancelSettle(): void {
    settleTimers.forEach((timer) => clearTimeout(timer))
    settleTimers = []
    if (settleFrame !== null && typeof cancelAnimationFrame === 'function') {
      cancelAnimationFrame(settleFrame)
    }
    settleFrame = null
  }

  function settle(): void {
    cancelSettle()
    if (typeof requestAnimationFrame === 'function') {
      settleFrame = requestAnimationFrame(() => {
        settleFrame = null
        measure('settle-frame')
      })
    }
    settleTimers = SETTLE_DELAYS_MS.map((delay) => setTimeout(() => measure(`settle-${delay}`), delay))
  }

  function onViewportResize(): void {
    measure('resize')
    settle()
  }

  function onViewportScroll(): void {
    measure('scroll')
  }

  function onFocusChange(event: FocusEvent): void {
    measure(event.type)
    settle()
  }

  function onWindowResize(): void {
    measure('window-resize')
    settle()
  }

  function onWindowScroll(): void {
    if (!keyboardOpen.value && window.scrollY !== 0) {
      measure('window-scroll')
    }
  }

  onMounted(() => {
    measure('mount')
    window.visualViewport?.addEventListener('resize', onViewportResize)
    window.visualViewport?.addEventListener('scroll', onViewportScroll)
    window.addEventListener('focusin', onFocusChange)
    window.addEventListener('focusout', onFocusChange)
    window.addEventListener('resize', onWindowResize)
    window.addEventListener('scroll', onWindowScroll, { passive: true })
  })
  onBeforeUnmount(() => {
    cancelSettle()
    window.visualViewport?.removeEventListener('resize', onViewportResize)
    window.visualViewport?.removeEventListener('scroll', onViewportScroll)
    window.removeEventListener('focusin', onFocusChange)
    window.removeEventListener('focusout', onFocusChange)
    window.removeEventListener('resize', onWindowResize)
    window.removeEventListener('scroll', onWindowScroll)
  })

  return computed((): Record<string, string> => {
    if (height.value === null) {
      return {}
    }
    const variables: Record<string, string> = {
      '--viewport-height': `${height.value}px`,
      '--viewport-offset-top': `${offsetTop.value}px`,
    }
    // The keyboard covers the home indicator: its inset would only leave a gap under the field.
    if (keyboardOpen.value) {
      variables['--safe-area-bottom'] = '0px'
    }
    return variables
  })
}
