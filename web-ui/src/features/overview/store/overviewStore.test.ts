import { flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { Overview, Payment, PaymentStatus } from '@/shared/api/types'
import { FakeServer, ok } from '@/test/fakeServer'
import { NOW, PAYER_ACCOUNT } from '@/test/fixtures'

import { OVERVIEW_FOLLOW_INTERVAL_MS, OVERVIEW_FOLLOW_MAX_RELOADS, useOverviewStore } from './overviewStore'

const OVERVIEW_PATH = /^\/overview$/
const DOCUMENT_ID = 20095394

function payment(status: PaymentStatus): Payment {
  return {
    documentId: DOCUMENT_ID,
    status,
    statusDescription: null,
    documentDate: '2026-05-20',
    documentNumber: '12',
    amount: '1262.50',
    currency: 'BYN',
    purpose: 'Оплата по счёту № 89',
    payerAccount: PAYER_ACCOUNT,
    payerUnp: '190000020',
    recipientName: 'ООО Альфа',
    recipientUnp: '200000101',
    recipientAccount: 'BY86ALFA30122000000000000002',
    recipientBankName: 'ОАО Банк',
    recipientBankBic: 'ALFABY2X',
    recipientBankCountryCode: 'BY',
    paymentType: '01',
    paymentUrgency: 'NORMAL',
    chargesType: 'OUR',
    reference: null,
    receivedAt: null,
    executedAt: null,
    favorite: false,
    createdByUserId: 30700047,
  }
}

function overview(balance: string, status: PaymentStatus): Overview {
  return {
    balances: [{ account: PAYER_ACCOUNT, currency: 'BYN', balance }],
    unavailableAccounts: [],
    totals: [{ currency: 'BYN', amount: balance }],
    recentPayments: [payment(status)],
    unavailableSections: [],
  }
}

describe('overviewStore', () => {
  let server: FakeServer

  beforeEach(() => {
    vi.useFakeTimers({ now: NOW })
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('rereadsTheOverviewUntilTheSignedPaymentIsExecuted', async () => {
    const answers = [overview('19830.00', 'ACCEPTED'), overview('19830.00', 'ACCEPTED'), overview('18567.50', 'EXECUTED')]
    server.on('GET', OVERVIEW_PATH, () => ok(answers.shift() ?? overview('0.00', 'REJECTED')))
    const store = useOverviewStore()

    await store.followPayment(DOCUMENT_ID)
    expect(store.overview?.balances[0]?.balance).toBe('19830.00')

    await vi.advanceTimersByTimeAsync(OVERVIEW_FOLLOW_INTERVAL_MS)
    await vi.advanceTimersByTimeAsync(OVERVIEW_FOLLOW_INTERVAL_MS)
    await flushPromises()

    expect(store.overview?.balances[0]?.balance).toBe('18567.50')
    expect(store.overview?.recentPayments[0]?.status).toBe('EXECUTED')
    await vi.advanceTimersByTimeAsync(OVERVIEW_FOLLOW_INTERVAL_MS * 3)
    expect(server.sent('GET', OVERVIEW_PATH)).toHaveLength(3)
  })

  it('stopsRereadingAfterTheLimitWhenThePaymentStaysInProgress', async () => {
    server.on('GET', OVERVIEW_PATH, ok(overview('19830.00', 'ACCEPTED')))
    const store = useOverviewStore()

    await store.followPayment(DOCUMENT_ID)
    await vi.advanceTimersByTimeAsync(OVERVIEW_FOLLOW_INTERVAL_MS * (OVERVIEW_FOLLOW_MAX_RELOADS + 3))

    expect(server.sent('GET', OVERVIEW_PATH)).toHaveLength(1 + OVERVIEW_FOLLOW_MAX_RELOADS)
  })

  it('stopsRereadingWhenTheSessionEnds', async () => {
    server.on('GET', OVERVIEW_PATH, ok(overview('19830.00', 'ACCEPTED')))
    const store = useOverviewStore()

    await store.followPayment(DOCUMENT_ID)
    store.reset()
    await vi.advanceTimersByTimeAsync(OVERVIEW_FOLLOW_INTERVAL_MS * 3)

    expect(server.sent('GET', OVERVIEW_PATH)).toHaveLength(1)
  })
})
