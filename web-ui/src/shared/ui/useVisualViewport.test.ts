import { mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h, nextTick } from 'vue'

import { useVisualViewport, type ViewportSample } from './useVisualViewport'

const LAYOUT_HEIGHT = 800

/** The part of `window.visualViewport` the composable reads, driven by the test like iOS Safari would. */
class FakeVisualViewport extends EventTarget {
  height = LAYOUT_HEIGHT
  offsetTop = 0

  move(height: number, offsetTop: number, event: 'resize' | 'scroll' = 'resize'): void {
    this.height = height
    this.offsetTop = offsetTop
    this.dispatchEvent(new Event(event))
  }
}

function mountLayout(onSample?: (sample: ViewportSample) => void): VueWrapper {
  const Host = defineComponent({
    setup() {
      const style = useVisualViewport({ onSample })
      return () => h('div', { 'data-test': 'shell', style: style.value }, [h('input', { 'data-test': 'field' })])
    },
  })
  return mount(Host, { attachTo: document.body })
}

function cssVars(wrapper: VueWrapper): Record<string, string> {
  const style = (wrapper.get('[data-test="shell"]').element as HTMLElement).style
  return {
    height: style.getPropertyValue('--viewport-height'),
    offsetTop: style.getPropertyValue('--viewport-offset-top'),
    safeAreaBottom: style.getPropertyValue('--safe-area-bottom'),
  }
}

describe('useVisualViewport', () => {
  let viewport: FakeVisualViewport
  let scrollY: number
  let scrollTo: ReturnType<typeof vi.fn>
  let wrapper: VueWrapper | null = null

  beforeEach(() => {
    vi.useFakeTimers()
    viewport = new FakeVisualViewport()
    scrollY = 0
    scrollTo = vi.fn((_x: number, y: number) => {
      scrollY = y
    })
    Object.defineProperty(window, 'visualViewport', { configurable: true, get: () => viewport })
    Object.defineProperty(window, 'scrollY', { configurable: true, get: () => scrollY })
    Object.defineProperty(window, 'scrollTo', { configurable: true, value: scrollTo })
    Object.defineProperty(document.documentElement, 'clientHeight', {
      configurable: true,
      get: () => LAYOUT_HEIGHT,
    })
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    vi.useRealTimers()
  })

  it('followsTheVisibleAreaWhileTheKeyboardIsOpen', async () => {
    wrapper = mountLayout()
    await nextTick()
    expect(cssVars(wrapper)).toEqual({ height: '800px', offsetTop: '0px', safeAreaBottom: '' })

    wrapper.get('[data-test="field"]').element.dispatchEvent(new FocusEvent('focusin', { bubbles: true }))
    scrollY = 300
    viewport.move(450, 300)
    await nextTick()

    // The shell is pinned to the visible part; the home-indicator inset sits under the keyboard.
    expect(cssVars(wrapper)).toEqual({ height: '450px', offsetTop: '300px', safeAreaBottom: '0px' })
    expect(scrollTo).not.toHaveBeenCalled()
  })

  it('returnsToTheFullViewportAfterTheKeyboardClosesWithStaleOffset', async () => {
    wrapper = mountLayout()
    const field = wrapper.get('[data-test="field"]').element

    field.dispatchEvent(new FocusEvent('focusin', { bubbles: true }))
    scrollY = 300
    viewport.move(450, 300)
    field.dispatchEvent(new FocusEvent('focusout', { bubbles: true }))
    // iOS reports the full height first and keeps the old offset until a later scroll event.
    viewport.move(LAYOUT_HEIGHT, 300)
    await nextTick()

    expect(cssVars(wrapper)).toEqual({ height: '800px', offsetTop: '0px', safeAreaBottom: '' })
    expect(scrollTo).toHaveBeenCalledWith(0, 0)
    expect(scrollY).toBe(0)

    viewport.offsetTop = 0
    await vi.runAllTimersAsync()
    expect(cssVars(wrapper)).toEqual({ height: '800px', offsetTop: '0px', safeAreaBottom: '' })
  })

  it('resyncsAfterBlurEvenWhenSafariSendsNoResizeEvent', async () => {
    wrapper = mountLayout()
    const field = wrapper.get('[data-test="field"]').element

    field.dispatchEvent(new FocusEvent('focusin', { bubbles: true }))
    viewport.move(450, 120)
    field.dispatchEvent(new FocusEvent('focusout', { bubbles: true }))
    // The keyboard is gone, but the viewport changed silently.
    viewport.height = LAYOUT_HEIGHT
    viewport.offsetTop = 0
    scrollY = 120
    await vi.advanceTimersByTimeAsync(1000)

    expect(cssVars(wrapper)).toEqual({ height: '800px', offsetTop: '0px', safeAreaBottom: '' })
    expect(scrollY).toBe(0)
  })

  it('keepsAnOffsetThatTheOpenKeyboardStillNeeds', async () => {
    wrapper = mountLayout()

    viewport.move(450, 600)
    await nextTick()

    // The visible area cannot start below the layout bottom: 800 - 450.
    expect(cssVars(wrapper).offsetTop).toBe('350px')
  })

  it('reportsFocusViewportAndScrollSamplesToTheDebugLog', async () => {
    const samples: ViewportSample[] = []
    wrapper = mountLayout((sample) => samples.push(sample))
    const field = wrapper.get('[data-test="field"]').element

    field.dispatchEvent(new FocusEvent('focusin', { bubbles: true }))
    scrollY = 300
    viewport.move(450, 300)
    field.dispatchEvent(new FocusEvent('focusout', { bubbles: true }))

    const events = samples.map((sample) => sample.event)
    expect(events).toContain('focusin')
    expect(events).toContain('resize')
    expect(events).toContain('focusout')
    expect(samples.find((sample) => sample.event === 'resize')).toMatchObject({
      height: 450,
      offsetTop: 300,
      layoutHeight: LAYOUT_HEIGHT,
      scrollY: 300,
    })
  })

  it('leavesCssFallbacksWithoutTheVisualViewportApi', () => {
    Object.defineProperty(window, 'visualViewport', { configurable: true, get: () => null })
    wrapper = mountLayout()

    expect(cssVars(wrapper)).toEqual({ height: '', offsetTop: '', safeAreaBottom: '' })
  })
})
