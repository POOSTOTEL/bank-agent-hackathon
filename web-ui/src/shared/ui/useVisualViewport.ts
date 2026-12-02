import { computed, onBeforeUnmount, onMounted, ref, type ComputedRef } from 'vue'

/**
 * Size and offset of the part of the page that is actually visible. On a phone the on-screen
 * keyboard shrinks only the visual viewport (iOS Safari ignores `interactive-widget`), so a
 * full-height layout sized by it keeps the message field right above the keyboard.
 * Returns CSS variables for a style binding; without the API the CSS fallbacks apply.
 */
export function useVisualViewport(): ComputedRef<Record<string, string>> {
  const height = ref<number | null>(null)
  const offsetTop = ref(0)

  function update(): void {
    const viewport = window.visualViewport
    if (viewport !== null && viewport !== undefined) {
      height.value = viewport.height
      offsetTop.value = viewport.offsetTop
    }
  }

  onMounted(() => {
    update()
    window.visualViewport?.addEventListener('resize', update)
    window.visualViewport?.addEventListener('scroll', update)
  })
  onBeforeUnmount(() => {
    window.visualViewport?.removeEventListener('resize', update)
    window.visualViewport?.removeEventListener('scroll', update)
  })

  return computed((): Record<string, string> =>
    height.value === null
      ? {}
      : { '--viewport-height': `${height.value}px`, '--viewport-offset-top': `${offsetTop.value}px` },
  )
}
