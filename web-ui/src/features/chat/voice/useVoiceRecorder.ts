import { onBeforeUnmount, ref, type Ref } from 'vue'

import { ru } from '@/shared/i18n/ru'

const PREFERRED_MIME_TYPES = ['audio/webm', 'audio/ogg', 'audio/mp4']
const FALLBACK_MIME_TYPE = 'audio/webm'
const ELAPSED_TICK_MS = 250

export type RecorderState = 'idle' | 'requesting' | 'recording'

export interface VoiceRecorder {
  state: Ref<RecorderState>
  elapsedMs: Ref<number>
  error: Ref<string | null>
  start: () => Promise<void>
  /** Ends the recording and hands the audio to `onRecorded`. */
  stop: () => void
  /** Ends the recording and discards the audio. */
  cancel: () => void
}

export function isVoiceRecordingSupported(): boolean {
  return (
    typeof MediaRecorder !== 'undefined' &&
    typeof navigator.mediaDevices?.getUserMedia === 'function'
  )
}

/** The facade takes the container type only, without the codec parameter of `MediaRecorder`. */
function containerType(mimeType: string): string {
  return mimeType.split(';')[0]?.trim() || FALLBACK_MIME_TYPE
}

export function useVoiceRecorder(onRecorded: (audio: Blob) => void): VoiceRecorder {
  const state = ref<RecorderState>('idle')
  const elapsedMs = ref(0)
  const error = ref<string | null>(null)

  let stream: MediaStream | null = null
  let recorder: MediaRecorder | null = null
  let chunks: Blob[] = []
  let timer: number | undefined
  let discardRecording = false
  let cancelledWhileRequesting = false

  function releaseMicrophone(): void {
    window.clearInterval(timer)
    stream?.getTracks().forEach((track) => track.stop())
    stream = null
    recorder = null
    state.value = 'idle'
  }

  function onRecorderStopped(mimeType: string): void {
    releaseMicrophone()
    if (discardRecording) {
      return
    }
    const audio = new Blob(chunks, { type: containerType(mimeType) })
    if (audio.size === 0) {
      error.value = ru.voice.emptyRecording
      return
    }
    onRecorded(audio)
  }

  function beginRecording(microphone: MediaStream): void {
    const mimeType = PREFERRED_MIME_TYPES.find((type) => MediaRecorder.isTypeSupported(type))
    const active = new MediaRecorder(microphone, mimeType === undefined ? {} : { mimeType })
    chunks = []
    discardRecording = false
    active.addEventListener('dataavailable', (event) => {
      if (event.data.size > 0) {
        chunks.push(event.data)
      }
    })
    active.addEventListener('stop', () => onRecorderStopped(active.mimeType))
    active.start()
    recorder = active

    const startedAt = Date.now()
    elapsedMs.value = 0
    timer = window.setInterval(() => {
      elapsedMs.value = Date.now() - startedAt
    }, ELAPSED_TICK_MS)
    state.value = 'recording'
  }

  async function start(): Promise<void> {
    if (state.value !== 'idle') {
      return
    }
    error.value = null
    cancelledWhileRequesting = false
    state.value = 'requesting'
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    } catch {
      error.value = ru.voice.microphoneUnavailable
      state.value = 'idle'
      return
    }
    if (cancelledWhileRequesting) {
      releaseMicrophone()
      return
    }
    beginRecording(stream)
  }

  function finish(discard: boolean): void {
    if (state.value === 'requesting') {
      cancelledWhileRequesting = true
      return
    }
    if (state.value === 'recording' && recorder !== null) {
      discardRecording = discard
      recorder.stop()
    }
  }

  onBeforeUnmount(() => finish(true))

  return {
    state,
    elapsedMs,
    error,
    start,
    stop: () => finish(false),
    cancel: () => finish(true),
  }
}
