import { describe, expect, it } from 'vitest'

import { ru } from '@/shared/i18n/ru'
import { chat } from '@/test/fixtures'

import { groupChatsByDay } from './chatGroups'

// 2026-12-02 12:00 in Minsk (UTC+3)
const NOW = new Date('2026-12-02T09:00:00Z')

function chatAt(chatId: string, updatedAt: string) {
  return chat({ chatId, updatedAt })
}

describe('groupChatsByDay', () => {
  it('groupsTodayYesterdayAndOlderByMinskDate', () => {
    const groups = groupChatsByDay(
      [
        chatAt('a', '2026-12-01T21:30:00Z'),
        chatAt('b', '2026-12-01T20:59:00Z'),
        chatAt('c', '2026-11-30T10:00:00Z'),
      ],
      NOW,
    )

    expect(groups.map((group) => group.label)).toEqual([ru.chat.today, ru.chat.yesterday, '30.11.2026'])
    expect(groups.map((group) => group.chats.map((item) => item.chatId))).toEqual([['a'], ['b'], ['c']])
  })

  it('ordersChatsInsideGroupByUpdatedAtDesc', () => {
    const groups = groupChatsByDay(
      [
        chatAt('early', '2026-12-02T05:00:00Z'),
        chatAt('late', '2026-12-02T08:00:00Z'),
        chatAt('middle', '2026-12-02T06:00:00Z'),
      ],
      NOW,
    )

    expect(groups).toHaveLength(1)
    expect(groups[0]?.chats.map((item) => item.chatId)).toEqual(['late', 'middle', 'early'])
  })

  it('labelsOlderGroupWithFullDate', () => {
    const groups = groupChatsByDay([chatAt('old', '2025-11-15T10:00:00Z')], NOW)

    expect(groups.map((group) => group.label)).toEqual(['15.11.2025'])
  })

  it('returnsNoGroupsForNoChats', () => {
    expect(groupChatsByDay([], NOW)).toEqual([])
  })
})
