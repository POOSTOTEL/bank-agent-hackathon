import { inject } from 'vue'

export const EMBEDDED_KEY = Symbol('embedded')

/** True when the module runs inside the bank app's WebView. */
export function useEmbedded(): boolean {
  return inject<boolean>(EMBEDDED_KEY, false)
}
