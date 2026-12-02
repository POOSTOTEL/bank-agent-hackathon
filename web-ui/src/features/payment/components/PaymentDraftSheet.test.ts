import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { useChatStore } from '@/features/chat/store/chatStore'
import type { PaymentIntent } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import { FakeServer, ok } from '@/test/fakeServer'
import { CHAT_ID, INTENT_ID, intentState, NOW, paymentIntent } from '@/test/fixtures'

import { usePaymentStore } from '../store/paymentStore'
import PaymentDraftSheet from './PaymentDraftSheet.vue'

const CANCEL_PATH = /^\/payment-intents\/[^/]+\/cancel$/
const OTHER_CHAT_ID = 'c0a8012e-0000-4000-8000-000000000009'

function element(testId: string): HTMLElement {
  const found = document.querySelector<HTMLElement>(`[data-test="${testId}"]`)
  if (found === null) {
    throw new Error(`no element ${testId}`)
  }
  return found
}

function exists(testId: string): boolean {
  return document.querySelector(`[data-test="${testId}"]`) !== null
}

function isDisabled(testId: string): boolean {
  return (element(testId) as HTMLButtonElement).disabled
}

describe('PaymentDraftSheet', () => {
  let server: FakeServer
  let current: PaymentIntent
  let wrapper: VueWrapper | null = null

  async function openSheet(intent: PaymentIntent = paymentIntent()): Promise<void> {
    current = intent
    const store = usePaymentStore()
    store.handleAgentActions([{ type: 'SHOW_PAYMENT_CONFIRMATION', paymentIntent: intent }])
    wrapper = mount(PaymentDraftSheet, { attachTo: document.body })
    store.openDraftSheet(intent.intentId)
    await flushPromises()
  }

  beforeEach(() => {
    vi.useFakeTimers({ now: NOW })
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
    server.on('GET', /^\/payment-intents\/[^/]+$/, () => ok(intentState(current)))
    useChatStore().activeChatId = CHAT_ID
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    document.body.innerHTML = ''
    vi.useRealTimers()
  })

  it('showsAllRequisitesWithActionsPinnedUnderThem', async () => {
    await openSheet()

    const sheet = element('sheet')
    expect(sheet.classList.contains('sheet--tall')).toBe(true)
    const body = element('sheet-body').textContent ?? ''
    expect(body).toContain('ООО АСТРА')
    expect(body).toContain('190000007')
    expect(body).toContain('BY86 ALFA 3012 2000 0000 0000 0002')
    expect(body).toContain('BY20 ALFA 3013 2000 0000 0000 0001')
    expect(body).toContain('ЗАО Альфа-Банк')
    expect(body).toContain('ALFABY2X')
    expect(body).toContain('Оплата по счёту 15 от 18.05.2026')
    expect(body).toContain('CP-007')
    expect(element('draft-sheet-deadline').textContent).toContain(ru.payment.draft.deadline)
    expect(element('draft-sheet-deadline').textContent).toContain('10:00')

    const footer = element('sheet-footer')
    expect(footer.contains(element('draft-sheet-cancel'))).toBe(true)
    expect(footer.contains(element('draft-sheet-confirm'))).toBe(true)
    expect(element('draft-sheet-cancel').textContent?.trim()).toBe(ru.payment.draft.cancel)
  })

  it('confirmOpensTheCodeStepOfTheSameIntent', async () => {
    await openSheet()

    element('draft-sheet-confirm').click()
    await flushPromises()

    const store = usePaymentStore()
    expect(store.draftSheetIntentId).toBeNull()
    expect(store.otpDialog?.intentId).toBe(INTENT_ID)
  })

  it('closeKeepsTheDraftActive', async () => {
    await openSheet()

    element('sheet-close').click()
    await flushPromises()

    const store = usePaymentStore()
    expect(store.draftSheetIntentId).toBeNull()
    expect(store.draftFor(CHAT_ID, NOW)?.intentId).toBe(INTENT_ID)
    expect(server.sent('POST', CANCEL_PATH)).toHaveLength(0)
  })

  it('cancelSendsTheCancellationAndShowsTheResult', async () => {
    await openSheet()
    const cancelledIntent = paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' })
    server.on('POST', CANCEL_PATH, ok(intentState(cancelledIntent)))

    element('draft-sheet-cancel').click()
    await flushPromises()

    expect(server.sent('POST', CANCEL_PATH)).toHaveLength(1)
    expect(element('draft-sheet-status').textContent).toContain(ru.payment.status.CANCELLED)
    expect(isDisabled('draft-sheet-cancel')).toBe(true)
  })

  it('cancellationThroughTheChatDisablesActionsAndShowsTheFinalStatus', async () => {
    await openSheet()

    usePaymentStore().handleAgentActions([
      {
        type: 'UPDATE_PAYMENT_STATUS',
        paymentIntent: paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' }),
      },
    ])
    await flushPromises()

    expect(element('draft-sheet-status').textContent).toContain(ru.payment.status.CANCELLED)
    expect(element('draft-sheet-outcome').textContent).toContain(ru.payment.closeReason.USER_CANCELLED)
    expect(element('draft-sheet-outcome').getAttribute('role')).toBe('status')
    expect(isDisabled('draft-sheet-cancel')).toBe(true)
    expect(isDisabled('draft-sheet-confirm')).toBe(true)
    expect(exists('draft-sheet-deadline')).toBe(false)
  })

  it('closesWhenAnotherChatIsOpened', async () => {
    await openSheet()

    useChatStore().activeChatId = OTHER_CHAT_ID
    await flushPromises()

    expect(exists('sheet')).toBe(false)
    expect(usePaymentStore().draftSheetIntentId).toBeNull()
  })
})
