import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { PaymentIntent } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import { FakeServer, gatewayPage, ok } from '@/test/fakeServer'
import { INTENT_ID, intentState, NOW, paymentIntent, REQUISITES_HASH } from '@/test/fixtures'

import { INTENT_POLL_INTERVAL_MS, usePaymentStore } from '../store/paymentStore'
import PaymentCard from './PaymentCard.vue'

const INTENT_PATH = /^\/payment-intents\/[^/]+$/
const TEN_MINUTES_MS = 10 * 60 * 1000
const NBSP = String.fromCharCode(0xa0)
const GROUP = String.fromCharCode(0x202f)

describe('PaymentCard', () => {
  let server: FakeServer
  let current: PaymentIntent
  let wrapper: VueWrapper | null = null

  async function mountCard(intent: PaymentIntent): Promise<VueWrapper> {
    current = intent
    usePaymentStore().intents[intent.intentId] = intent
    wrapper = mount(PaymentCard, { props: { intentId: intent.intentId } })
    await flushPromises()
    return wrapper
  }

  beforeEach(() => {
    vi.useFakeTimers({ now: NOW })
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
    server.on('GET', INTENT_PATH, () => ok(intentState(current)))
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    vi.useRealTimers()
  })

  it('showsRequisitesFromBankWithTheirSourcesAndTimer', async () => {
    const card = await mountCard(paymentIntent())

    expect(card.get('[data-test="payment-amount"]').text()).toBe(`1${GROUP}250,50${NBSP}BYN`)
    expect(card.get('[data-test="payment-recipient"]').text()).toBe('ООО АСТРА')
    const text = card.text()
    expect(text).toContain('190000007')
    expect(text).toContain('BY86 ALFA 3012 2000 0000 0000 0002')
    expect(text).toContain('BY20 ALFA 3013 2000 0000 0000 0001')
    expect(text).toContain('Оплата по счёту 15 от 18.05.2026')
    expect(text).toContain('ALFABY2X')
    const sources = card.get('[data-test="payment-sources"]').findAll('li')
    expect(sources).toHaveLength(2)
    expect(sources[0]?.text()).toContain(`${ru.payment.field.RECIPIENT_NAME}, ${ru.payment.field.RECIPIENT_ACCOUNT}:`)
    expect(sources[0]?.text()).toContain('CP-007')
    expect(card.get('[data-test="payment-status"]').text()).toBe(ru.payment.status.AWAITING_CONFIRMATION)
    expect(card.get('[data-test="payment-timer"]').text()).toContain('10:00')
  })

  it('paymentCardShowsAllRequisites', async () => {
    const card = await mountCard(paymentIntent())

    function row(testId: string): { label: string; value: string } {
      const value = card.get(`[data-test="${testId}"]`)
      const label = value.element.closest('[data-test="payment-row"]')?.querySelector('dt')?.textContent ?? ''
      return { label: label.trim(), value: value.text() }
    }

    expect(card.get('[data-test="payment-amount"]').text()).toBe(`1${GROUP}250,50${NBSP}BYN`)
    expect(card.get('[data-test="payment-amount"] [data-test="amount-currency"]').text()).toBe('BYN')
    expect(row('payment-recipient')).toEqual({ label: ru.payment.field.RECIPIENT_NAME, value: 'ООО АСТРА' })
    expect(row('payment-unp')).toEqual({ label: ru.payment.field.RECIPIENT_UNP, value: '190000007' })
    expect(row('payment-recipient-account')).toEqual({
      label: ru.payment.field.RECIPIENT_ACCOUNT,
      value: 'BY86 ALFA 3012 2000 0000 0000 0002',
    })
    expect(row('payment-purpose')).toEqual({
      label: ru.payment.field.PURPOSE,
      value: 'Оплата по счёту 15 от 18.05.2026',
    })
    expect(row('payment-payer-account')).toEqual({
      label: ru.payment.field.PAYER_ACCOUNT,
      value: 'BY20 ALFA 3013 2000 0000 0000 0001',
    })
    const actions = card.get('[data-test="payment-actions"]')
    expect(actions.find('[data-test="payment-confirm"]').exists()).toBe(true)
    expect(actions.find('[data-test="payment-cancel"]').exists()).toBe(true)
  })

  it('showsInsufficientFundsWarningWithAmounts', async () => {
    const card = await mountCard(
      paymentIntent({
        warnings: [
          {
            code: 'INSUFFICIENT_FUNDS',
            message: 'На счёте не хватает денег.',
            available: '1000.00',
            required: '1250.50',
            shortfall: '250.50',
          },
        ],
      }),
    )

    const warning = card.get('[data-test="payment-warning"]').text()
    expect(warning).toContain('На счёте не хватает денег.')
    expect(warning).toContain(`1${GROUP}000,00${NBSP}BYN`)
    expect(warning).toContain(`250,50${NBSP}BYN`)
  })

  it('pollsIntentStateWhileAwaitingAndStopsAfterUnmount', async () => {
    const card = await mountCard(paymentIntent())
    expect(server.sent('GET', INTENT_PATH)).toHaveLength(1)

    await vi.advanceTimersByTimeAsync(INTENT_POLL_INTERVAL_MS)
    expect(server.sent('GET', INTENT_PATH)).toHaveLength(2)

    card.unmount()
    wrapper = null
    await vi.advanceTimersByTimeAsync(INTENT_POLL_INTERVAL_MS * 3)
    expect(server.sent('GET', INTENT_PATH)).toHaveLength(2)
  })

  it('stopsPollingOnceIntentIsFinal', async () => {
    await mountCard(paymentIntent())
    current = paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' })
    await vi.advanceTimersByTimeAsync(INTENT_POLL_INTERVAL_MS)
    const afterFinal = server.sent('GET', INTENT_PATH).length

    await vi.advanceTimersByTimeAsync(INTENT_POLL_INTERVAL_MS * 3)

    expect(server.sent('GET', INTENT_PATH)).toHaveLength(afterFinal)
  })

  it('confirmButtonOpensOtpWindowWithoutSendingConfirmation', async () => {
    const card = await mountCard(paymentIntent())

    await card.get('[data-test="payment-confirm"]').trigger('click')

    expect(usePaymentStore().otpDialog).toEqual({ intentId: INTENT_ID, requisitesHash: REQUISITES_HASH })
    expect(server.sent('POST', /confirm$/)).toHaveLength(0)
  })

  it('cancelButtonCancelsIntentAndShowsCancelled', async () => {
    server.on('POST', /cancel$/, () => {
      current = paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' })
      return ok(intentState(current))
    })
    const card = await mountCard(paymentIntent())

    await card.get('[data-test="payment-cancel"]').trigger('click')
    await flushPromises()

    expect(server.sent('POST', /cancel$/)).toHaveLength(1)
    expect(card.get('[data-test="payment-status"]').text()).toBe(ru.payment.status.CANCELLED)
    expect(card.get('[data-test="payment-outcome"]').text()).toContain(ru.payment.closeReason.USER_CANCELLED)
    expect(card.find('[data-test="payment-confirm"]').exists()).toBe(false)
  })

  it('showsExpiredWhenTimerRunsOutAndAsksFacadeForState', async () => {
    const card = await mountCard(paymentIntent())
    server.on('GET', INTENT_PATH, () => gatewayPage(502))
    await vi.advanceTimersByTimeAsync(TEN_MINUTES_MS - 1000)
    expect(card.get('[data-test="payment-timer"]').text()).toContain('0:01')
    const requestsBefore = server.sent('GET', INTENT_PATH).length

    await vi.advanceTimersByTimeAsync(1000)

    expect(card.get('[data-test="payment-status"]').text()).toBe(ru.payment.status.EXPIRED)
    expect(card.get('[data-test="payment-outcome"]').text()).toContain(ru.payment.statusText.EXPIRED)
    expect(card.find('[data-test="payment-confirm"]').exists()).toBe(false)
    expect(server.sent('GET', INTENT_PATH).length).toBeGreaterThan(requestsBefore)
  })

  it('showsAcceptedByBankWithReference', async () => {
    const card = await mountCard(
      paymentIntent({ status: 'CONFIRMED', documentStatus: 'ACCEPTED', bankReference: 'REF-77' }),
    )

    expect(card.get('[data-test="payment-status"]').text()).toBe(ru.payment.status.CONFIRMED)
    const outcome = card.get('[data-test="payment-outcome"]').text()
    expect(outcome).toContain(ru.payment.statusText.CONFIRMED)
    expect(outcome).toContain('REF-77')
  })

  it('showsReadableErrorWhenStateCannotBeRead', async () => {
    server.on('GET', INTENT_PATH, () => gatewayPage(502))
    const card = await mountCard(paymentIntent())

    expect(card.get('[data-test="payment-error"]').text()).toContain(ru.errors.GATEWAY_UNAVAILABLE)
  })

  it('agentStatusUpdateMarksTheCardCancelledAndRemovesItsActions', async () => {
    const card = await mountCard(paymentIntent())

    current = paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' })
    usePaymentStore().handleAgentActions([{ type: 'UPDATE_PAYMENT_STATUS', paymentIntent: current }])
    await flushPromises()

    expect(card.get('[data-test="payment-status"]').text()).toBe(ru.payment.status.CANCELLED)
    expect(card.find('[data-test="payment-actions"]').exists()).toBe(false)
    expect(card.find('[data-test="payment-timer"]').exists()).toBe(false)
    const polls = server.sent('GET', INTENT_PATH).length
    await vi.advanceTimersByTimeAsync(INTENT_POLL_INTERVAL_MS * 2)
    expect(server.sent('GET', INTENT_PATH)).toHaveLength(polls)
  })
})
