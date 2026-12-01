import { ru } from '@/shared/i18n/ru'

const LOCALE = 'ru-RU'
const MS_PER_SECOND = 1000
const SECONDS_PER_MINUTE = 60

const dateTimeFormat = new Intl.DateTimeFormat(LOCALE, {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
})
const timeFormat = new Intl.DateTimeFormat(LOCALE, { hour: '2-digit', minute: '2-digit' })
const dateFormat = new Intl.DateTimeFormat(LOCALE, { day: '2-digit', month: '2-digit', year: 'numeric' })

export function formatDateTime(isoInstant: string): string {
  return dateTimeFormat.format(new Date(isoInstant))
}

export function formatTime(isoInstant: string): string {
  return timeFormat.format(new Date(isoInstant))
}

/** Formats a calendar date `YYYY-MM-DD` without shifting it by the browser time zone. */
export function formatCalendarDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-').map(Number)
  if (year === undefined || month === undefined || day === undefined) {
    return isoDate
  }
  return dateFormat.format(new Date(year, month - 1, day))
}

/** `m:ss` of the time left; a started second counts as a whole one, an elapsed deadline is `0:00`. */
export function formatCountdown(remainingMs: number): string {
  return formatMinutesSeconds(Math.ceil(remainingMs / MS_PER_SECOND))
}

/** `m:ss` of the time passed. */
export function formatElapsed(elapsedMs: number): string {
  return formatMinutesSeconds(Math.floor(elapsedMs / MS_PER_SECOND))
}

function formatMinutesSeconds(totalSeconds: number): string {
  const seconds = Math.max(0, totalSeconds)
  const minutes = Math.floor(seconds / SECONDS_PER_MINUTE)
  return `${minutes}:${String(seconds % SECONDS_PER_MINUTE).padStart(2, '0')}`
}

/** Step duration: milliseconds below one second, seconds with one decimal above. */
export function formatDuration(durationMs: number): string {
  if (durationMs < MS_PER_SECOND) {
    return `${durationMs} ${ru.units.milliseconds}`
  }
  const seconds = (durationMs / MS_PER_SECOND).toFixed(1).replace('.', ',')
  return `${seconds} ${ru.units.seconds}`
}
