import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'
import { h } from 'vue'

import BottomSheet from './BottomSheet.vue'

function element(selector: string): HTMLElement {
  const found = document.querySelector<HTMLElement>(selector)
  if (found === null) {
    throw new Error(`no element ${selector}`)
  }
  return found
}

function pressKey(key: string, shiftKey = false): void {
  document.dispatchEvent(new KeyboardEvent('keydown', { key, shiftKey, bubbles: true, cancelable: true }))
}

describe('BottomSheet', () => {
  let wrapper: VueWrapper | null = null

  async function mountSheet(props: { open: boolean; persistent?: boolean }): Promise<VueWrapper> {
    wrapper = mount(BottomSheet, {
      attachTo: document.body,
      props: { title: 'Мои счета', ...props },
      slots: {
        default: () => [
          h('button', { 'data-test': 'first' }, 'Первая'),
          h('button', { 'data-test': 'last' }, 'Последняя'),
        ],
      },
    })
    await flushPromises()
    return wrapper
  }

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    document.body.innerHTML = ''
  })

  it('bottomSheetTrapsFocusAndClosesOnEscape', async () => {
    const opener = document.createElement('button')
    document.body.append(opener)
    opener.focus()
    const sheet = await mountSheet({ open: false })
    expect(document.querySelector('[data-test="sheet"]')).toBeNull()

    await sheet.setProps({ open: true })
    await flushPromises()

    const dialog = element('[data-test="sheet"]')
    expect(dialog.getAttribute('role')).toBe('dialog')
    expect(dialog.getAttribute('aria-modal')).toBe('true')
    expect(element('[data-test="sheet-handle"]')).toBeTruthy()
    expect(dialog.contains(document.activeElement)).toBe(true)

    element('[data-test="last"]').focus()
    pressKey('Tab')
    expect(document.activeElement).toBe(element('[data-test="sheet-close"]'))
    pressKey('Tab', true)
    expect(document.activeElement).toBe(element('[data-test="last"]'))

    pressKey('Escape')
    expect(sheet.emitted('close')).toHaveLength(1)

    await sheet.setProps({ open: false })
    await flushPromises()
    expect(document.activeElement).toBe(opener)
  })

  it('closesOnBackdropTapButNotOnTapInsideSheet', async () => {
    const sheet = await mountSheet({ open: true })

    element('[data-test="sheet"]').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    expect(sheet.emitted('close')).toBeUndefined()

    element('[data-test="sheet-backdrop"]').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    expect(sheet.emitted('close')).toHaveLength(1)
  })

  it('persistentSheetIgnoresEscapeAndBackdrop', async () => {
    const sheet = await mountSheet({ open: true, persistent: true })

    pressKey('Escape')
    element('[data-test="sheet-backdrop"]').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))

    expect(sheet.emitted('close')).toBeUndefined()
    expect(element('[data-test="sheet"]').contains(document.activeElement)).toBe(true)
  })

  it('footerStaysOutsideTheScrolledBodyAndTallSheetIsMarked', async () => {
    wrapper = mount(BottomSheet, {
      attachTo: document.body,
      props: { title: 'Черновик', open: true, tall: true },
      slots: {
        default: () => [h('p', 'Реквизиты')],
        footer: () => [h('button', { 'data-test': 'footer-action' }, 'Подтвердить')],
      },
    })
    await flushPromises()

    const footer = element('[data-test="sheet-footer"]')
    expect(footer.contains(element('[data-test="footer-action"]'))).toBe(true)
    expect(element('[data-test="sheet-body"]').contains(footer)).toBe(false)
    expect(element('[data-test="sheet"]').classList.contains('sheet--tall')).toBe(true)
  })

  it('swipeDownOnTheHandleAreaClosesTheSheet', async () => {
    const sheet = await mountSheet({ open: true })
    const grip = element('[data-test="sheet-grip"]')

    swipe(grip, 200, 230)
    expect(sheet.emitted('close')).toBeUndefined()

    swipe(grip, 200, 320)
    expect(sheet.emitted('close')).toHaveLength(1)
  })
})

function swipe(target: HTMLElement, fromY: number, toY: number): void {
  target.dispatchEvent(touch('touchstart', fromY))
  target.dispatchEvent(touch('touchend', toY))
}

function touch(type: string, clientY: number): Event {
  const event = new Event(type, { bubbles: true, cancelable: true })
  const point = { clientX: 0, clientY }
  Object.assign(event, { touches: type === 'touchend' ? [] : [point], changedTouches: [point] })
  return event
}
