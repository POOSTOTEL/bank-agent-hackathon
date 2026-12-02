import type {
  AccountBalance,
  DemoClient,
  ModelProfile,
  Payment,
  PaymentRecipient,
} from '@/shared/api/types'

/** Synthetic data in the shape of the bank mock seeds; used only by the fake facade. */

export const FAKE_USER_ID = 30700047

/** The client whose balance is too low for the demo payment. */
export const LOW_BALANCE_CLIENT_ID = 2000000022

export const DEMO_CLIENTS: DemoClient[] = [
  {
    clientId: 2000000020,
    name: 'Индивидуальный предприниматель Васин Александр Сергеевич',
    unp: '791006979',
    type: 'SOLE_PROPRIETOR',
    accountCount: 2,
    busy: false,
  },
  {
    clientId: LOW_BALANCE_CLIENT_ID,
    name: 'Индивидуальный предприниматель Белый Александр Александрович',
    unp: '915081561',
    type: 'SOLE_PROPRIETOR',
    accountCount: 1,
    busy: false,
  },
  {
    clientId: 2000000024,
    name: 'Индивидуальный предприниматель Краснов Семен Иванович',
    unp: '922117914',
    type: null,
    accountCount: 0,
    busy: false,
  },
]

export const BALANCES: Record<number, AccountBalance[]> = {
  2000000020: [
    { account: 'BY23BPSB30121962750139330010', currency: 'BYN', balance: '24950.00' },
    { account: 'BY54BPSB30121692710539330020', currency: 'BYN', balance: '19830.00' },
  ],
  [LOW_BALANCE_CLIENT_ID]: [
    { account: 'BY66BPSB30121962750139330012', currency: 'BYN', balance: '18.00' },
  ],
  2000000024: [],
}

export const TOTALS: Record<number, string> = {
  2000000020: '44780.00',
  [LOW_BALANCE_CLIENT_ID]: '18.00',
}

export const ALFA: PaymentRecipient = {
  name: 'ООО Альфа',
  unp: '200000101',
  account: 'BY02BPSB30121962750139330000',
  bankName: "ОАО 'СБЕР БАНК' Г.МИНСК",
  bankBic: 'BPSBBY2X',
}

export const ALFA_COUNTERPARTY_ID = 'CP-001'

export const LAST_ALFA_PAYMENT = {
  documentId: 20095210,
  reference: 'IFT0000020095210',
  amount: '1250.00',
  /** `amount` minus the balance of the low-balance client. */
  shortfallForLowBalance: '1232.00',
  date: '2026-11-18',
  purpose: 'Оплата по договору поставки № 12 от 01.10.2026',
}

export const RENT_PAYMENT = {
  documentId: 20095197,
  reference: 'IFT0000020095197',
  amount: '1450.00',
  recipientName: 'ООО Бизнес-центр Меридиан',
}

export function payment(
  overrides: Partial<Payment> & Pick<Payment, 'documentId' | 'status'>,
): Payment {
  return {
    statusDescription: null,
    documentDate: null,
    documentNumber: null,
    amount: null,
    currency: null,
    purpose: null,
    payerAccount: null,
    payerUnp: null,
    recipientName: null,
    recipientUnp: null,
    recipientAccount: null,
    recipientBankName: null,
    recipientBankBic: null,
    recipientBankCountryCode: null,
    paymentType: null,
    paymentUrgency: null,
    chargesType: null,
    reference: null,
    receivedAt: null,
    executedAt: null,
    favorite: false,
    createdByUserId: FAKE_USER_ID,
    ...overrides,
  }
}

export function initialPayments(): Payment[] {
  return [
    payment({ documentId: 20095300, status: 'DRAFT', statusDescription: 'Черновик' }),
    payment({
      documentId: LAST_ALFA_PAYMENT.documentId,
      status: 'EXECUTED',
      statusDescription: 'Исполнен',
      documentDate: LAST_ALFA_PAYMENT.date,
      amount: LAST_ALFA_PAYMENT.amount,
      currency: 'BYN',
      purpose: LAST_ALFA_PAYMENT.purpose,
      recipientName: ALFA.name,
      recipientUnp: ALFA.unp,
      recipientAccount: ALFA.account,
      reference: LAST_ALFA_PAYMENT.reference,
    }),
    payment({
      documentId: RENT_PAYMENT.documentId,
      status: 'EXECUTED',
      statusDescription: 'Исполнен',
      documentDate: '2026-11-04',
      amount: RENT_PAYMENT.amount,
      currency: 'BYN',
      purpose: 'Арендная плата за ноябрь 2026 г. по договору аренды № 7',
      recipientName: RENT_PAYMENT.recipientName,
      recipientUnp: '200000116',
      reference: RENT_PAYMENT.reference,
    }),
  ]
}

export const MODEL_PROFILES: ModelProfile[] = [
  {
    id: 'default',
    model: 'deepseek/deepseek-v4.1-flash-1017',
    toolMode: 'NATIVE',
    inputPricePerMillionTokens: '0.20',
    outputPricePerMillionTokens: '0.80',
    priceCurrency: 'USD',
  },
  {
    id: 'qwen',
    model: 'qwen/qwen3-next-80b',
    toolMode: 'JSON',
    inputPricePerMillionTokens: '0.15',
    outputPricePerMillionTokens: '0.60',
    priceCurrency: 'USD',
  },
  {
    id: 'stub',
    model: 'stub',
    toolMode: 'NATIVE',
    inputPricePerMillionTokens: null,
    outputPricePerMillionTokens: null,
    priceCurrency: null,
  },
]
