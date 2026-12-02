import type { Chat } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'

export interface ChatGroup {
  label: string
  chats: Chat[]
}

const LOCALE = 'ru-RU'
const DEFAULT_TIME_ZONE = 'Europe/Minsk'
const MS_PER_DAY = 24 * 60 * 60 * 1000
const DAY_PARTS = { year: 'numeric', month: '2-digit', day: '2-digit' } as const

/** Splits chats into calendar days of the given time zone, newest first; a chat belongs to the day of its last update. */
export function groupChatsByDay(
  chats: Chat[],
  now: Date,
  timeZone: string = DEFAULT_TIME_ZONE,
): ChatGroup[] {
  const dayOf = dayFormatter(timeZone)
  const today = dayOf(now)
  const yesterday = dayOf(new Date(now.getTime() - MS_PER_DAY))
  const groups = new Map<string, ChatGroup>()

  const newestFirst = [...chats].sort((a, b) => Date.parse(b.updatedAt) - Date.parse(a.updatedAt))
  for (const chat of newestFirst) {
    const day = dayOf(new Date(chat.updatedAt))
    const group = groups.get(day) ?? { label: labelOf(day, today, yesterday), chats: [] }
    group.chats.push(chat)
    groups.set(day, group)
  }
  return [...groups.values()]
}

function labelOf(day: string, today: string, yesterday: string): string {
  if (day === today) {
    return ru.chat.today
  }
  return day === yesterday ? ru.chat.yesterday : day
}

function dayFormatter(timeZone: string): (instant: Date) => string {
  const format = new Intl.DateTimeFormat(LOCALE, { ...DAY_PARTS, timeZone })
  return (instant) => format.format(instant)
}
