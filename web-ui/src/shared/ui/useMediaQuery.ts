import { onBeforeUnmount, ref, type Ref } from 'vue'

/** Laptop format, see the breakpoints in `tokens.css`. */
export const LAPTOP_MEDIA_QUERY = '(min-width: 1280px)'

export function useMediaQuery(query: string): Ref<boolean> {
  const media = window.matchMedia(query)
  const matches = ref(media.matches)
  const update = (event: MediaQueryListEvent): void => {
    matches.value = event.matches
  }
  media.addEventListener('change', update)
  onBeforeUnmount(() => media.removeEventListener('change', update))
  return matches
}
