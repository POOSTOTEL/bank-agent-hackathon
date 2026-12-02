import { ru } from '@/shared/i18n/ru'

const LOCALE = 'ru-RU'
const MS_PER_SECOND = 1000

const dateTimeFormat = new Intl.DateTimeFormat(LOCALE, {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
})

export function formatDateTime(isoInstant: string): string {
  return dateTimeFormat.format(new Date(isoInstant))
}

/** Step duration: milliseconds below one second, seconds with one decimal above. */
export function formatDuration(durationMs: number): string {
  if (durationMs < MS_PER_SECOND) {
    return `${durationMs} ${ru.units.milliseconds}`
  }
  const seconds = (durationMs / MS_PER_SECOND).toFixed(1).replace('.', ',')
  return `${seconds} ${ru.units.seconds}`
}
