import { describe, expect, it } from 'vitest'

import { createViewportLog, formatSample, isViewportDebugEnabled } from './viewportDebug'

const SAMPLE = {
  event: 'resize',
  height: 450.4,
  offsetTop: 300,
  layoutHeight: 800,
  scrollY: 300,
  keyboardOpen: true,
  time: 0,
}

describe('viewportDebug', () => {
  it('isOnOnlyWithTheQueryFlag', () => {
    expect(isViewportDebugEnabled(new URL('https://bank.test/app/?embed=1&debugViewport=1'))).toBe(true)
    expect(isViewportDebugEnabled(new URL('https://bank.test/app/?embed=1'))).toBe(false)
    expect(isViewportDebugEnabled(new URL('https://bank.test/app/?debugViewport=0'))).toBe(false)
  })

  it('recordsSamplesForTheOverlayAndTheInspector', () => {
    const log = createViewportLog()

    log.record(SAMPLE)

    expect(log.samples.value).toEqual([SAMPLE])
    expect(window.__viewportLog).toEqual([SAMPLE])
    expect(formatSample(SAMPLE)).toBe('resize h=450 top=300 layout=800 scrollY=300 kb')
  })
})
