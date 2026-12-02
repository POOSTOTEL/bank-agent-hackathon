import { describe, expect, it } from 'vitest'

import { formatAmount, formatMoney, splitMoneyText, type MoneyTextPart } from './money'

/** Narrow no-break space between digit groups, no-break space before the currency. */
const GROUP = ' '
const NBSP = ' '

function moneyIn(text: string): string[] {
  return splitMoneyText(text)
    .filter((part) => part.money)
    .map((part) => part.text)
}

function joined(parts: MoneyTextPart[]): string {
  return parts.map((part) => part.text).join('')
}

describe('money formatting', () => {
  it('groupsDigitsWithNarrowNoBreakSpaceAndKeepsCurrencyOnTheSameLine', () => {
    expect(formatMoney('10000.00', 'BYN')).toBe(`10${GROUP}000,00${NBSP}BYN`)
    expect(formatMoney('-1535.5', 'USD')).toBe(`−1${GROUP}535,5${NBSP}USD`)
    expect(formatMoney('999', null)).toBe('999')
    expect(formatAmount('12345678901234567.89')).toBe(
      `12${GROUP}345${GROUP}678${GROUP}901${GROUP}234${GROUP}567,89`,
    )
  })

  describe('model text', () => {
    it.each([
      ['Остаток 10000.00 BYN на счёте.', `10${GROUP}000,00${NBSP}BYN`],
      ['Оплачено 1 250,50 BYN.', `1${GROUP}250,50${NBSP}BYN`],
      [`Итого 500${NBSP}000,00${NBSP}USD`, `500${GROUP}000,00${NBSP}USD`],
      ['Списано 300 EUR', `300${NBSP}EUR`],
      ['Курс не нужен: 75.5 RUB', `75,5${NBSP}RUB`],
      ['Сумма 1500 руб. к оплате', `1${GROUP}500${NBSP}руб.`],
      ['Сумма 2000 рублей', `2${GROUP}000${NBSP}рублей`],
      ['Платёж 120,00 бел. руб.', `120,00${NBSP}бел.${NBSP}руб.`],
      ['Возврат -15.00 BYN', `−15,00${NBSP}BYN`],
      ['(100 BYN)', `100${NBSP}BYN`],
    ])('formats the amount in %s', (text, amount) => {
      expect(moneyIn(text)).toEqual([amount])
    })

    it('formatsEveryAmountAndKeepsTheRestOfTheText', () => {
      const parts = splitMoneyText('Платежи на 100 BYN и 2500.75 USD.')

      expect(parts).toEqual([
        { text: 'Платежи на ', money: false },
        { text: `100${NBSP}BYN`, money: true },
        { text: ' и ', money: false },
        { text: `2${GROUP}500,75${NBSP}USD`, money: true },
        { text: '.', money: false },
      ])
    })

    it.each([
      ['УНП 190000001', 'a 9-digit УНП'],
      ['УНП 190000001, счёт BY20ALFA30132000000000000001', 'УНП and IBAN'],
      ['Счёт BY20ALFA30132000000000000001 BYN', 'IBAN followed by its currency'],
      ['Счёт BY23 BPSB 3012 1962 7501 3933 0010 BYN', 'an IBAN written in groups'],
      ['Платёж от 20.05.2026', 'a date'],
      ['Документ 2026-05-20 и m-12345 BYN', 'an ISO date and an id'],
      ['Найдено 3 платежа', 'a count'],
      ['Сумма 1,250.50 USD', 'an English-grouped number it cannot read for sure'],
      ['Сумма 1.250 BYN', 'three fraction digits'],
      ['Код 100BYNX', 'a currency code glued to other letters'],
      ['Ставка 15%', 'a percentage'],
      ['Версия 2.5 сервиса', 'a number without currency'],
    ])('leaves %s untouched (%s)', (text) => {
      const parts = splitMoneyText(text)

      expect(parts.filter((part) => part.money)).toEqual([])
      expect(joined(parts)).toBe(text)
    })

    it('keepsTextWithoutAmountsAsOnePart', () => {
      expect(splitMoneyText('Готово.')).toEqual([{ text: 'Готово.', money: false }])
      expect(splitMoneyText('')).toEqual([])
    })
  })
})
