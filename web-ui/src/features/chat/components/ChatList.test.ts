import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { formatTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import { chat } from '@/test/fixtures'

import { useChatStore } from '../store/chatStore'
import ChatList from './ChatList.vue'

describe('ChatList', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-02T09:00:00Z'))
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('showsDayGroupHeadingsAndClockTimeOfEachChat', () => {
    const store = useChatStore()
    store.chats = [
      chat({ chatId: 'a', title: 'Платёж Альфе', updatedAt: '2026-12-02T07:05:00Z' }),
      chat({ chatId: 'b', title: 'Остатки', updatedAt: '2026-12-01T10:00:00Z' }),
    ]

    const list = mount(ChatList)

    expect(list.findAll('[data-test="chat-group"]').map((node) => node.text())).toEqual([
      ru.chat.today,
      ru.chat.yesterday,
    ])
    const items = list.findAll('[data-test="chat-item"]')
    expect(items.map((item) => item.find('.chats__title').text())).toEqual(['Платёж Альфе', 'Остатки'])
    expect(items.map((item) => item.find('time').text())).toEqual([
      formatTime('2026-12-02T07:05:00Z'),
      formatTime('2026-12-01T10:00:00Z'),
    ])
    expect(items[0]?.find('time').text()).toMatch(/^\d{2}:\d{2}$/)
  })
})
