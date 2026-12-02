import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { PaymentIntent } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'
import { deferred, FakeServer, ok, problem, type FakeResponse } from '@/test/fakeServer'
import { INTENT_ID, intentState, NOW, paymentIntent, REQUISITES_HASH } from '@/test/fixtures'

import { usePaymentStore } from '../store/paymentStore'
import OtpDialog from './OtpDialog.vue'

const CONFIRM_PATH = /^\/payment-intents\/[^/]+\/confirm$/
const INTENT_PATH = /^\/payment-intents\/[^/]+$/
const TEN_MINUTES_MS = 10 * 60 * 1000

function element<T extends Element = HTMLElement>(testId: string): T {
  const found = document.querySelector<T>(`[data-test="${testId}"]`)
  if (found === null) {
    throw new Error(`no element ${testId}`)
  }
  return found
}

function exists(testId: string): boolean {
  return document.querySelector(`[data-test="${testId}"]`) !== null
}

async function typeCode(code: string): Promise<void> {
  const input = element<HTMLInputElement>('otp-input')
  input.value = code
  input.dispatchEvent(new Event('input'))
  await flushPromises()
}

async function click(testId: string): Promise<void> {
  element(testId).click()
  await flushPromises()
}

describe('OtpDialog', () => {
  let server: FakeServer
  let current: PaymentIntent
  let wrapper: VueWrapper | null = null

  async function openDialog(intent: PaymentIntent = paymentIntent()): Promise<void> {
    current = intent
    const store = usePaymentStore()
    store.intents[intent.intentId] = intent
    wrapper = mount(OtpDialog, { attachTo: document.body })
    store.openOtpDialog(intent.intentId)
    await flushPromises()
  }

  beforeEach(() => {
    vi.useFakeTimers({ now: NOW })
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
    server.on('GET', INTENT_PATH, () => ok(intentState(current)))
    server.on('GET', /^\/overview$/, ok({ balances: [], unavailableAccounts: [], totals: [], recentPayments: [], unavailableSections: [] }))
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = null
    document.body.innerHTML = ''
    vi.useRealTimers()
  })

  it('opensWithFocusOnCodeFieldAndShowsWhatIsSigned', async () => {
    await openDialog()

    expect(document.activeElement).toBe(element('otp-input'))
    const text = element('otp-dialog').textContent ?? ''
    expect(text).toContain('ООО АСТРА')
    expect(text).toContain('BY86 ALFA 3012 2000 0000 0000 0002')
    expect(element<HTMLButtonElement>('otp-submit').disabled).toBe(true)
  })

  it('sendsCodeWithHashOfShownRequisitesOnlyOnButtonClick', async () => {
    server.on('POST', CONFIRM_PATH, () =>
      ok(intentState(paymentIntent({ status: 'CONFIRMED', documentStatus: 'ACCEPTED', bankReference: 'REF-1' }))),
    )
    await openDialog()
    await typeCode(' 123456 ')

    element('otp-input').dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }))
    element('otp-input').closest('form')?.dispatchEvent(new Event('submit', { cancelable: true }))
    await flushPromises()
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)

    await click('otp-submit')

    const sent = server.sent('POST', CONFIRM_PATH)
    expect(sent).toHaveLength(1)
    expect(sent[0]?.path).toBe(`/payment-intents/${INTENT_ID}/confirm`)
    expect(sent[0]?.body).toEqual({ otp: '123456', requisitesHash: REQUISITES_HASH })
  })

  it('showsCheckingAndSendsOnceOnDoubleClick', async () => {
    const reply = deferred<FakeResponse>()
    server.on('POST', CONFIRM_PATH, () => reply.promise)
    await openDialog()
    await typeCode('123456')

    const submit = element<HTMLButtonElement>('otp-submit')
    submit.click()
    submit.click()
    await flushPromises()

    expect(exists('otp-checking')).toBe(true)
    expect(element('otp-checking').textContent).toContain(ru.otp.checking)
    expect(submit.disabled).toBe(true)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(1)

    reply.resolve(ok(intentState(paymentIntent({ status: 'CONFIRMED', documentStatus: 'ACCEPTED' }))))
    await flushPromises()
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(1)
  })

  it('showsInvalidCodeWithAttemptsLeftAndClearsField', async () => {
    server.on(
      'POST',
      CONFIRM_PATH,
      problem(422, 'OTP_INVALID', 'Неверный код подтверждения. Осталось попыток: 2.', { attemptsLeft: 2 }),
    )
    await openDialog()
    await typeCode('000000')

    await click('otp-submit')

    const error = element('otp-error').textContent ?? ''
    expect(error.trim()).toBe('Неверный код подтверждения. Осталось попыток: 2.')
    expect(element<HTMLInputElement>('otp-input').value).toBe('')
    expect(element('otp-input').getAttribute('aria-invalid')).toBe('true')
    expect(usePaymentStore().intents[INTENT_ID]?.otpAttemptsLeft).toBe(2)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(1)
  })

  it('showsFinalFailureWhenAttemptsAreExhausted', async () => {
    server.on('POST', CONFIRM_PATH, () => {
      current = paymentIntent({ status: 'FAILED', closeReason: 'OTP_ATTEMPTS_EXHAUSTED', otpAttemptsLeft: 0 })
      return problem(422, 'OTP_INVALID', 'Неверный код подтверждения.', { attemptsLeft: 0 })
    })
    await openDialog(paymentIntent({ otpAttemptsLeft: 1 }))
    await typeCode('000000')

    await click('otp-submit')

    expect(exists('otp-input')).toBe(false)
    expect(element('otp-outcome').textContent).toContain(ru.payment.closeReason.OTP_ATTEMPTS_EXHAUSTED)
  })

  it('showsAcceptedByBankAfterValidCode', async () => {
    server.on('POST', CONFIRM_PATH, () =>
      ok(intentState(paymentIntent({ status: 'CONFIRMED', documentStatus: 'ACCEPTED', bankReference: 'REF-1' }))),
    )
    await openDialog()
    await typeCode('123456')

    await click('otp-submit')

    const outcome = element('otp-outcome').textContent ?? ''
    expect(outcome).toContain(ru.payment.statusText.CONFIRMED)
    expect(outcome).toContain('REF-1')
    expect(document.activeElement?.getAttribute('data-test')).toBe('otp-close')
    expect(server.sent('GET', /^\/overview$/)).toHaveLength(1)
  })

  it('showsCancelledWhenIntentWasCancelledElsewhere', async () => {
    server.on('POST', CONFIRM_PATH, () => {
      current = paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' })
      return problem(409, 'INTENT_ALREADY_FINAL', 'Платёж уже отменён.')
    })
    await openDialog()
    await typeCode('123456')

    await click('otp-submit')

    expect(element('otp-outcome').textContent).toContain(ru.payment.closeReason.USER_CANCELLED)
  })

  it('showsExpiredWhenDeadlinePassesWithDialogOpen', async () => {
    await openDialog()
    await typeCode('123456')

    await vi.advanceTimersByTimeAsync(TEN_MINUTES_MS)

    expect(exists('otp-submit')).toBe(false)
    expect(element('otp-outcome').textContent).toContain(ru.payment.statusText.EXPIRED)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)
  })

  it('closesOnEscapeWithoutSendingAndReturnsFocus', async () => {
    const opener = document.createElement('button')
    document.body.append(opener)
    opener.focus()
    await openDialog()
    await typeCode('123456')

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
    await flushPromises()

    expect(usePaymentStore().otpDialog).toBeNull()
    expect(exists('otp-dialog')).toBe(false)
    expect(document.activeElement).toBe(opener)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)
  })

  it('keepsTabFocusInsideDialog', async () => {
    await openDialog()
    await typeCode('123456')
    const lastButton = element('otp-close')
    lastButton.focus()

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true }))

    expect(document.activeElement?.getAttribute('data-test')).toBe('sheet-close')
  })

  it('otpSheetSendsOnlyFromButton', async () => {
    const reply = deferred<FakeResponse>()
    server.on('POST', CONFIRM_PATH, () => reply.promise)
    await openDialog()

    expect(exists('sheet-handle')).toBe(true)
    await typeCode('123456')
    await vi.advanceTimersByTimeAsync(5000)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)

    await click('otp-submit')
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(1)

    await click('otp-submit')
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(1)

    reply.resolve(ok(intentState(paymentIntent({ status: 'CONFIRMED', documentStatus: 'ACCEPTED' }))))
    await flushPromises()
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(1)
  })

  it('pastedCodeWithSpaceIsNormalisedToSixDigits', async () => {
    await openDialog()

    await typeCode('123 456')

    expect(element<HTMLInputElement>('otp-input').value).toBe('123456')
    expect(element<HTMLButtonElement>('otp-submit').disabled).toBe(false)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)
  })

  it('otpInputUsesNumericOneTimeCode', async () => {
    await openDialog()
    const input = element<HTMLInputElement>('otp-input')

    expect(input.getAttribute('inputmode')).toBe('numeric')
    expect(input.getAttribute('autocomplete')).toBe('one-time-code')

    await typeCode('12a34')
    expect(input.value).toBe('1234')
    expect(element<HTMLButtonElement>('otp-submit').disabled).toBe(true)
    await typeCode('123456')
    expect(element<HTMLButtonElement>('otp-submit').disabled).toBe(false)
  })

  it('agentActionOpensDialogButNeverSendsCode', async () => {
    wrapper = mount(OtpDialog, { attachTo: document.body })
    const intent = paymentIntent()
    current = intent

    usePaymentStore().handleAgentActions([{ type: 'OPEN_OTP_DIALOG', paymentIntent: intent }])
    await flushPromises()

    expect(exists('otp-dialog')).toBe(true)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)
  })

  it('doesNotOpenForIntentThatIsNoLongerAwaiting', async () => {
    await openDialog(paymentIntent({ status: 'EXPIRED', closeReason: 'CONFIRMATION_TIMEOUT' }))

    expect(usePaymentStore().otpDialog).toBeNull()
    expect(exists('otp-dialog')).toBe(false)
  })

  it('cancellationThroughTheChatReplacesTheCodeFieldWithTheFinalStatus', async () => {
    await openDialog()

    usePaymentStore().handleAgentActions([
      {
        type: 'UPDATE_PAYMENT_STATUS',
        paymentIntent: paymentIntent({ status: 'CANCELLED', closeReason: 'USER_CANCELLED' }),
      },
    ])
    await flushPromises()

    expect(exists('otp-input')).toBe(false)
    expect(exists('otp-submit')).toBe(false)
    expect(element('otp-outcome').textContent).toContain(ru.payment.closeReason.USER_CANCELLED)
    expect(server.sent('POST', CONFIRM_PATH)).toHaveLength(0)
  })
})
