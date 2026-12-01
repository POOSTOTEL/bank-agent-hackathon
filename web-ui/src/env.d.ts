/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** `true` replaces the facade with the in-browser fake (development without a backend). */
  readonly VITE_FAKE_FACADE?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
