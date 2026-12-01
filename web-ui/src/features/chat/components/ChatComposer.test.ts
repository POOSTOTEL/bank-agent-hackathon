import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ru } from '@/shared/i18n/ru'
import { FakeServer, ok } from '@/test/fakeServer'
import { chat, exchange } from '@/test/fixtures'

import ChatComposer from './ChatComposer.vue'

/** Stands in for the browser recorder: hands out one chunk of audio when stopped. */
class FakeMediaRecorder extends EventTarget {
  static instances: FakeMediaRecorder[] = []
  static chunk = new Blob(['voice'], { type: 'audio/webm;codecs=opus' })

  static isTypeSupported(type: string): boolean {
    return type === 'audio/webm'
  }

  readonly mimeType = 'audio/webm;codecs=opus'
  state: 'inactive' | 'recording' = 'inactive'

  constructor(
    readonly stream: MediaStream,
    readonly options: MediaRecorderOptions,
  ) {
    super()
    FakeMediaRecorder.instances.push(this)
  }

  start(): void {
    this.state = 'recording'
  }

  stop(): void {
    this.state = 'inactive'
    const event = new Event('dataavailable') as Event & { data: Blob }
    event.data = FakeMediaRecorder.chunk
    this.dispatchEvent(event)
    this.dispatchEvent(new Event('stop'))
  }
}

const VOICE_PATH = /^\/chats\/[^/]+\/voice$/

describe('ChatComposer', () => {
  let server: FakeServer
  let wrapper: VueWrapper | null = null
  const stopTrack = vi.fn()
  let getUserMedia: () => Promise<MediaStream>

  beforeEach(() => {
    vi.useFakeTimers({ now: Date.parse('2026-05-20T10:00:00Z') })
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
    server.on('GET', /^\/chats$/, ok({ items: [chat()] }))
    server.on('POST', /^\/chats$/, ok(chat(), 201))
    server.on('POST', /^\/chats\/[^/]+\/messages$/, ok(exchange('Остатки')))
    server.on('POST', VOICE_PATH, ok({ transcript: 'Остатки', ...exchange('Остатки') }))
    FakeMediaRecorder.instances = []
    FakeMediaRecorder.chunk = new Blob(['voice'], { type: 'audio/webm;codecs=opus' })
    stopTrack.mockReset()
    getUserMedia = () => Promise.resolve({ getTracks: () => [{ stop: stopTrack }] } as unknown as MediaStream)
    vi.stubGlobal('MediaRecorder', FakeMediaRecorder)
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      value: { getUserMedia: () => getUserMedia() },
    })
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    vi.useRealTimers()
  })

  async function mountComposer(): Promise<VueWrapper> {
    wrapper = mount(ChatComposer)
    await flushPromises()
    return wrapper
  }

  it('sendsTextOnEnterButNotOnShiftEnter', async () => {
    const composer = await mountComposer()
    const input = composer.get('[data-test="message-input"]')
    await input.setValue('Остатки')

    await input.trigger('keydown', { key: 'Enter', shiftKey: true })
    await flushPromises()
    expect(server.sent('POST', /messages$/)).toHaveLength(0)

    await input.trigger('keydown', { key: 'Enter' })
    await flushPromises()

    expect(server.sent('POST', /messages$/)[0]?.body).toEqual({ text: 'Остатки', modelProfile: null })
    expect((input.element as HTMLTextAreaElement).value).toBe('')
  })

  it('recordsWithIndicatorAndSendsAudioWithoutCodecParameter', async () => {
    const composer = await mountComposer()

    await composer.get('[data-test="voice-start"]').trigger('click')
    await flushPromises()
    expect(composer.get('[data-test="recording"]').text()).toContain(ru.voice.recording)
    expect(composer.get('[data-test="recording"]').text()).toContain('0:00')

    await vi.advanceTimersByTimeAsync(3000)
    expect(composer.get('[data-test="recording"]').text()).toContain('0:03')

    await composer.get('[data-test="voice-stop"]').trigger('click')
    await flushPromises()

    const sent = server.sent('POST', VOICE_PATH)
    expect(sent).toHaveLength(1)
    expect(sent[0]?.headers.get('Content-Type')).toBe('audio/webm')
    expect(FakeMediaRecorder.instances[0]?.options).toEqual({ mimeType: 'audio/webm' })
    expect(stopTrack).toHaveBeenCalled()
    expect(composer.find('[data-test="recording"]').exists()).toBe(false)
  })

  it('cancelDiscardsRecordingAndReleasesMicrophone', async () => {
    const composer = await mountComposer()
    await composer.get('[data-test="voice-start"]').trigger('click')
    await flushPromises()

    await composer.get('[data-test="voice-cancel"]').trigger('click')
    await flushPromises()

    expect(server.sent('POST', VOICE_PATH)).toHaveLength(0)
    expect(stopTrack).toHaveBeenCalled()
    expect(composer.find('[data-test="message-input"]').exists()).toBe(true)
  })

  it('cancelWhileAskingForMicrophoneSendsNothing', async () => {
    let grant: (stream: MediaStream) => void = () => undefined
    getUserMedia = () => new Promise((resolve) => (grant = resolve))
    const composer = await mountComposer()
    await composer.get('[data-test="voice-start"]').trigger('click')
    expect(composer.get('[data-test="recording"]').text()).toContain(ru.voice.requesting)

    await composer.get('[data-test="voice-cancel"]').trigger('click')
    grant({ getTracks: () => [{ stop: stopTrack }] } as unknown as MediaStream)
    await flushPromises()

    expect(FakeMediaRecorder.instances).toHaveLength(0)
    expect(stopTrack).toHaveBeenCalled()
    expect(server.sent('POST', VOICE_PATH)).toHaveLength(0)
  })

  it('explainsDeniedMicrophone', async () => {
    getUserMedia = () => Promise.reject(new DOMException('denied', 'NotAllowedError'))
    const composer = await mountComposer()

    await composer.get('[data-test="voice-start"]').trigger('click')
    await flushPromises()

    expect(composer.get('[data-test="voice-error"]').text()).toBe(ru.voice.microphoneUnavailable)
    expect(composer.find('[data-test="recording"]').exists()).toBe(false)
  })

  it('explainsEmptyRecordingInsteadOfSendingIt', async () => {
    FakeMediaRecorder.chunk = new Blob([], { type: 'audio/webm' })
    const composer = await mountComposer()
    await composer.get('[data-test="voice-start"]').trigger('click')
    await flushPromises()

    await composer.get('[data-test="voice-stop"]').trigger('click')
    await flushPromises()

    expect(composer.get('[data-test="voice-error"]').text()).toBe(ru.voice.emptyRecording)
    expect(server.sent('POST', VOICE_PATH)).toHaveLength(0)
  })
})
