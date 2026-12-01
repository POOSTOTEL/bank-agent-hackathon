import { onBeforeUnmount, onMounted, type Ref } from 'vue'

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
 * Keeps keyboard focus inside `container` while the owning component is mounted, closes it on
 * Escape and returns focus to the element that had it before.
 */
export function useFocusTrap(container: Ref<HTMLElement | null>, close: () => void): void {
  let previouslyFocused: HTMLElement | null = null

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
    const active = document.activeElement
    const outside = !(active instanceof Node) || container.value?.contains(active) !== true
    if (event.shiftKey && (active === first || outside)) {
      event.preventDefault()
      last.focus()
    } else if (!event.shiftKey && (active === last || outside)) {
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

  onMounted(() => {
    previouslyFocused = document.activeElement instanceof HTMLElement ? document.activeElement : null
    document.addEventListener('keydown', onKeydown)
    focusInitialElement()
  })

  onBeforeUnmount(() => {
    document.removeEventListener('keydown', onKeydown)
    previouslyFocused?.focus()
  })
}
