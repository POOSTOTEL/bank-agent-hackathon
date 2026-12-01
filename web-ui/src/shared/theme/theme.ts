import { ref, type Ref } from 'vue'

export type Theme = 'light' | 'dark'

const STORAGE_KEY = 'bank-agent.theme'
const DARK_SCHEME_QUERY = '(prefers-color-scheme: dark)'

function initialTheme(): Theme {
  const stored = window.localStorage.getItem(STORAGE_KEY)
  if (stored === 'light' || stored === 'dark') {
    return stored
  }
  return window.matchMedia(DARK_SCHEME_QUERY).matches ? 'dark' : 'light'
}

const theme = ref<Theme>('light')

function apply(next: Theme): void {
  theme.value = next
  document.documentElement.dataset.theme = next
}

/** Applies the stored theme, or the system one on the first visit. */
export function initTheme(): void {
  apply(initialTheme())
}

export function useTheme(): { theme: Ref<Theme>; toggleTheme: () => void } {
  function toggleTheme(): void {
    const next: Theme = theme.value === 'dark' ? 'light' : 'dark'
    window.localStorage.setItem(STORAGE_KEY, next)
    apply(next)
  }
  return { theme, toggleTheme }
}
