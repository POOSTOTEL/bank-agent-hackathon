import { describe, expect, it } from 'vitest'

import { shortClientName, withoutLegalForm } from './clientName'

describe('clientName', () => {
  it('shortensFullLegalFormOfSoleProprietorOnly', () => {
    expect(shortClientName('Индивидуальный предприниматель Петров Петр Сергеевич')).toBe('ИП Петров Петр Сергеевич')
    expect(shortClientName('ОАО МотоДеталь')).toBe('ОАО МотоДеталь')
  })

  it('dropsLegalFormInFrontOfName', () => {
    expect(withoutLegalForm('Индивидуальный предприниматель Петров Петр')).toBe('Петров Петр')
    expect(withoutLegalForm('РУП Минскэнерго')).toBe('Минскэнерго')
    expect(withoutLegalForm('Минскэнерго')).toBe('Минскэнерго')
  })
})
