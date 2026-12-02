import type { HostBridge, HostInit } from './hostBridge'

const EMBED_PARAM = 'embed'
const EMBED_ENABLED = '1'

let activeBridge: HostBridge | null = null

/** The module runs inside the bank app's WebView when the URL carries `embed=1`. */
export function isEmbedded(url: URL): boolean {
  return url.searchParams.get(EMBED_PARAM) === EMBED_ENABLED
}

/** Origins allowed to host the module: `VITE_HOST_ORIGINS` (comma separated) or, when unset, this origin. */
export function parseHostOrigins(configured: string | undefined, ownOrigin: string): string[] {
  const origins = (configured ?? '')
    .split(',')
    .map((origin) => origin.trim())
    .filter((origin) => origin !== '')
  return origins.length > 0 ? origins : [ownOrigin]
}

export function setActiveHostBridge(bridge: HostBridge | null): void {
  activeBridge = bridge
}

/** Writes the host's safe-area insets into the CSS variables that `tokens.css` defines. */
export function applySafeArea(safeArea: HostInit['safeArea'], root: HTMLElement): void {
  root.style.setProperty('--safe-area-top', `${safeArea.top}px`)
  root.style.setProperty('--safe-area-bottom', `${safeArea.bottom}px`)
}

/**
 * Leaves the module. Embedded, the host closes the view and keeps owning its session token;
 * otherwise `signOut` ends the demo session.
 */
export function exitModule(signOut: () => void): void {
  if (activeBridge === null) {
    signOut()
    return
  }
  activeBridge.close()
}
