const SOLE_PROPRIETOR_FULL = /^Индивидуальный предприниматель\s+/i
const SOLE_PROPRIETOR_SHORT = 'ИП '
const LEGAL_FORM = /^(Индивидуальный предприниматель|ИП|ООО|ОДО|ОАО|ЗАО|ЧУП|РУП|УП)\s+/i

/** Name for a narrow header: the full legal form of a sole proprietor takes half the line. */
export function shortClientName(name: string): string {
  return name.replace(SOLE_PROPRIETOR_FULL, SOLE_PROPRIETOR_SHORT)
}

/** The name itself, without the legal form in front of it. */
export function withoutLegalForm(name: string): string {
  return name.replace(LEGAL_FORM, '').trim()
}
