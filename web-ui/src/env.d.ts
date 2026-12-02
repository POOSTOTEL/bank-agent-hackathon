/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** `true` replaces the facade with the in-browser fake (development without a backend). */
  readonly VITE_FAKE_FACADE?: string
  /** Origins allowed to host the module in a WebView, comma separated; the module's own origin when empty. */
  readonly VITE_HOST_ORIGINS?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
