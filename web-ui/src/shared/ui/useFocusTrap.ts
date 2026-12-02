import { nextTick, onBeforeUnmount, onMounted, watch, type Ref } from 'vue'

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(',')

const INITIAL_FOCUS_SELECTOR = '[data-initial-focus]'

/**
 * Keeps keyboard focus inside `container` while `active` is true, calls `close` on Escape and
 * returns focus to the element that had it before activation.
 */
export function useFocusTrap(
  container: Ref<HTMLElement | null>,
  close: () => void,
  active: Ref<boolean>,
): void {
  let previouslyFocused: HTMLElement | null = null
  let trapping = false

  function focusableElements(): HTMLElement[] {
    return Array.from(container.value?.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR) ?? [])
  }

  function focusInitialElement(): void {
    const initial =
      container.value?.querySelector<HTMLElement>(INITIAL_FOCUS_SELECTOR) ??
      focusableElements()[0] ??
      container.value
    initial?.focus()
  }

  function keepFocusInside(event: KeyboardEvent): void {
    const elements = focusableElements()
    const first = elements[0]
    const last = elements[elements.length - 1]
    if (first === undefined || last === undefined) {
      event.preventDefault()
      container.value?.focus()
      return
    }
    const focused = document.activeElement
    const outside = !(focused instanceof Node) || container.value?.contains(focused) !== true
    if (event.shiftKey && (focused === first || outside)) {
      event.preventDefault()
      last.focus()
    } else if (!event.shiftKey && (focused === last || outside)) {
      event.preventDefault()
      first.focus()
    }
  }

  // The listener is on the document: focus can fall out of the container when the focused control
  // becomes disabled, and the next Tab still has to land inside.
  function onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      event.preventDefault()
      close()
    } else if (event.key === 'Tab') {
      keepFocusInside(event)
    }
  }

  async function start(): Promise<void> {
    if (trapping) {
      return
    }
    trapping = true
    previouslyFocused = document.activeElement instanceof HTMLElement ? document.activeElement : null
    document.addEventListener('keydown', onKeydown)
    await nextTick()
    focusInitialElement()
  }

  function stop(): void {
    if (!trapping) {
      return
    }
    trapping = false
    document.removeEventListener('keydown', onKeydown)
    previouslyFocused?.focus()
    previouslyFocused = null
  }

  watch(active, (isActive) => (isActive ? void start() : stop()))
  onMounted(() => {
    if (active.value) {
      void start()
    }
  })
  onBeforeUnmount(stop)
}
