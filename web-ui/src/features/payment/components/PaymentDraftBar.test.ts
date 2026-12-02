import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { useChatStore } from '@/features/chat/store/chatStore'
import type { PaymentIntent } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import { FakeServer, ok } from '@/test/fakeServer'
import { CHAT_ID, INTENT_ID, intentState, NOW, paymentIntent } from '@/test/fixtures'

import { usePaymentStore } from '../store/paymentStore'
import PaymentDraftBar from './PaymentDraftBar.vue'

const NBSP = String.fromCharCode(0xa0)
const OTHER_CHAT_ID = 'c0a8012e-0000-4000-8000-000000000009'

function touch(type: string, clientY: number): Event {
  const event = new Event(type, { bubbles: true, cancelable: true })
  const point = { clientX: 0, clientY }
  Object.assign(event, { touches: type === 'touchend' ? [] : [point], changedTouches: [point] })
  return event
}

describe('PaymentDraftBar', () => {
  let wrapper: VueWrapper | null = null

  function show(intent: PaymentIntent): void {
    usePaymentStore().handleAgentActions([{ type: 'SHOW_PAYMENT_CONFIRMATION', paymentIntent: intent }])
  }

  async function mountBar(): Promise<VueWrapper> {
    wrapper = mount(PaymentDraftBar, { attachTo: document.body })
    await flushPromises()
    return wrapper
  }

  beforeEach(() => {
    vi.useFakeTimers({ now: NOW })
    setActivePinia(createPinia())
    const server = new FakeServer()
    server.install()
    server.on('GET', /^\/payment-intents\/[^/]+$/, ok(intentState(paymentIntent())))
    useChatStore().activeChatId = CHAT_ID
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    document.body.innerHTML = ''
    vi.useRealTimers()
  })

  it('showsRecipientAndAmountOfTheActiveDraft', async () => {
    show(paymentIntent())
    const bar = await mountBar()

    expect(bar.get('[data-test="draft-bar-title"]').text()).toBe(ru.payment.draft.title)
    expect(bar.get('[data-test="draft-bar-recipient"]').text()).toBe('ООО АСТРА')
    expect(bar.get('[data-test="draft-bar-amount"]').text()).toBe(`1${NBSP}250,50${NBSP}BYN`)
    const open = bar.get('[data-test="draft-bar-open"]')
    expect(open.text()).toBe(ru.payment.draft.open)
    expect(open.attributes('aria-haspopup')).toBe('dialog')
    expect(open.attributes('aria-expanded')).toBe('false')
  })

  it('isAbsentWithoutAnAwaitingDraftInTheCurrentChat', async () => {
    show(paymentIntent({ chatId: OTHER_CHAT_ID }))
    const bar = await mountBar()

    expect(bar.find('[data-test="draft-bar"]').exists()).toBe(false)
  })

  it('opensTheSheetByButtonTapAndSwipeUp', async () => {
    show(paymentIntent())
    const bar = await mountBar()
    const store = usePaymentStore()

    await bar.get('[data-test="draft-bar-open"]').trigger('click')
    expect(store.draftSheetIntentId).toBe(INTENT_ID)
    store.closeDraftSheet()

    await bar.get('[data-test="draft-bar-recipient"]').trigger('click')
    expect(store.draftSheetIntentId).toBe(INTENT_ID)
    store.closeDraftSheet()

    const grip = bar.get('[data-test="draft-bar"]').element
    grip.dispatchEvent(touch('touchstart', 300))
    grip.dispatchEvent(touch('touchend', 200))
    expect(store.draftSheetIntentId).toBe(INTENT_ID)
  })

  it('disappearsWhenTheDraftIsCancelledThroughTheChatOrExpires', async () => {
    show(paymentIntent())
    const bar = await mountBar()
    const store = usePaymentStore()

    store.handleAgentActions([
      {
        type: 'UPDATE_PAYMENT_STATUS',
        paymentIntent: paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' }),
      },
    ])
    await flushPromises()
    expect(bar.find('[data-test="draft-bar"]').exists()).toBe(false)

    show(paymentIntent({ intentId: 'intent-2', expiresAt: '2026-05-20T10:00:05Z' }))
    await flushPromises()
    expect(bar.find('[data-test="draft-bar"]').exists()).toBe(true)
    await vi.advanceTimersByTimeAsync(6000)
    expect(bar.find('[data-test="draft-bar"]').exists()).toBe(false)
  })

  it('followsTheCurrentChat', async () => {
    show(paymentIntent())
    const bar = await mountBar()

    useChatStore().activeChatId = OTHER_CHAT_ID
    await flushPromises()

    expect(bar.find('[data-test="draft-bar"]').exists()).toBe(false)
  })
})
