import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import type { ChatMessage, MessageExchange, MessagePage } from '@/shared/api/types'
import { deferred, FakeServer, ok, type FakeResponse } from '@/test/fakeServer'
import { CHAT_ID, exchange, message, userMessage } from '@/test/fixtures'

import { useChatStore } from '../store/chatStore'
import MessageFeed from './MessageFeed.vue'

const MESSAGES_PATH = /^\/chats\/[^/]+\/messages$/
const VIEWPORT_PX = 500
const ITEM_PX = 100
const LOAD_OLDER_PX = 40

function messages(from: number, to: number): ChatMessage[] {
  const items: ChatMessage[] = []
  for (let index = from; index <= to; index += 1) {
    items.push(index % 2 === 0 ? userMessage(`Вопрос ${index}`, `m-${index}`) : message({ messageId: `m-${index}` }))
  }
  return items
}

/**
 * happy-dom does no layout: this lays the feed out as a column of 100px items under a 40px
 * "load older" button, inside a 500px scroll box whose `scrollTop` the browser would clamp.
 */
function layOut(wrapper: VueWrapper): HTMLElement {
  const scroller = wrapper.get('[data-test="feed"]').element as HTMLElement
  let scrollTop = 0
  const items = (): Element[] => Array.from(scroller.querySelectorAll('.feed__item'))
  const header = (): number => (scroller.querySelector('[data-test="load-older"]') === null ? 0 : LOAD_OLDER_PX)
  const scrollHeight = (): number => header() + items().length * ITEM_PX
  Object.defineProperty(scroller, 'clientHeight', { configurable: true, get: () => VIEWPORT_PX })
  Object.defineProperty(scroller, 'scrollHeight', { configurable: true, get: scrollHeight })
  Object.defineProperty(scroller, 'scrollTop', {
    configurable: true,
    get: () => scrollTop,
    set: (value: number) => {
      scrollTop = Math.min(Math.max(0, value), Math.max(0, scrollHeight() - VIEWPORT_PX))
    },
  })
  vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(function (this: Element) {
    const index = items().indexOf(this)
    const top = this === scroller || index < 0 ? 0 : header() + index * ITEM_PX - scrollTop
    const height = this === scroller ? VIEWPORT_PX : ITEM_PX
    return DOMRect.fromRect({ x: 0, y: top, width: 360, height })
  })
  return scroller
}

async function settle(): Promise<void> {
  await flushPromises()
  await new Promise((resolve) => setTimeout(resolve, 20))
}

async function scrollTo(scroller: HTMLElement, top: number): Promise<void> {
  scroller.scrollTop = top
  scroller.dispatchEvent(new Event('scroll'))
  await settle()
}

function maxScroll(scroller: HTMLElement): number {
  return scroller.scrollHeight - VIEWPORT_PX
}

/** Screen offset of a message from the top of the feed. */
function offsetOf(scroller: HTMLElement, messageId: string): number {
  const item = scroller.querySelector(`[data-anchor-id="${messageId}"]`)
  return item === null ? Number.NaN : item.getBoundingClientRect().top
}

describe('MessageFeed', () => {
  let server: FakeServer

  beforeEach(() => {
    setActivePinia(createPinia())
    server = new FakeServer()
    server.install()
    server.on('GET', /^\/chats$/, ok({ items: [] }))
  })

  async function openFeed(page: MessagePage): Promise<{ wrapper: VueWrapper; scroller: HTMLElement }> {
    server.on('GET', MESSAGES_PATH, ok(page))
    const wrapper = mount(MessageFeed)
    const scroller = layOut(wrapper)
    await useChatStore().openChat(CHAT_ID)
    await settle()
    return { wrapper, scroller }
  }

  it('opensAChatAtItsLatestMessage', async () => {
    const { scroller } = await openFeed({ items: messages(1, 10), nextBefore: null })

    expect(scroller.scrollTop).toBe(maxScroll(scroller))
  })

  it('followsNewMessagesOnlyWhileTheUserIsAtTheEnd', async () => {
    const { scroller } = await openFeed({ items: messages(1, 10), nextBefore: null })
    const store = useChatStore()

    store.appendEventMessages(CHAT_ID, [message({ messageId: 'event-1', role: 'SYSTEM_EVENT' })])
    await settle()
    expect(scroller.scrollTop).toBe(maxScroll(scroller))

    await scrollTo(scroller, 120)
    store.appendEventMessages(CHAT_ID, [message({ messageId: 'event-2', role: 'SYSTEM_EVENT' })])
    await settle()
    expect(scroller.scrollTop).toBe(120)
  })

  it('bringsTheFeedToTheEndWhenTheUserSendsAMessageWhileReadingHistory', async () => {
    const { scroller } = await openFeed({ items: messages(1, 10), nextBefore: null })
    const answer = deferred<FakeResponse>()
    server.on('POST', MESSAGES_PATH, () => answer.promise)
    await scrollTo(scroller, 100)

    const sending = useChatStore().sendText('Сколько на счёте?')
    await settle()
    expect(scroller.scrollTop).toBe(maxScroll(scroller))

    const reply: MessageExchange = exchange('Сколько на счёте?', { text: 'На счёте 100 BYN.' }, '99')
    answer.resolve(ok(reply))
    await sending
    await settle()
    expect(scroller.scrollTop).toBe(maxScroll(scroller))
  })

  it('keepsTheMessageBeingReadInPlaceWhenOlderHistoryLoads', async () => {
    const { scroller } = await openFeed({ items: messages(5, 14), nextBefore: 'cursor-1' })
    const older = deferred<FakeResponse>()
    server.on('GET', MESSAGES_PATH, (request) =>
      request.query.get('before') === null ? ok({ items: [], nextBefore: null }) : older.promise,
    )
    const store = useChatStore()

    await scrollTo(scroller, 30)
    const anchorOffset = offsetOf(scroller, 'm-5')
    // A confirmation arrives at the end while the older page is on its way.
    store.appendEventMessages(CHAT_ID, [message({ messageId: 'event-1', role: 'SYSTEM_EVENT' })])
    await settle()
    older.resolve(ok({ items: messages(1, 5), nextBefore: null }))
    await settle()

    expect(store.messages.map((item) => item.messageId).filter((id) => id === 'm-5')).toHaveLength(1)
    expect(store.messages[0]?.messageId).toBe('m-1')
    expect(offsetOf(scroller, 'm-5')).toBe(anchorOffset)
  })

  it('requestsAnOlderPageOnceWhileItIsLoading', async () => {
    const { scroller } = await openFeed({ items: messages(5, 14), nextBefore: 'cursor-1' })
    const older = deferred<FakeResponse>()
    server.on('GET', MESSAGES_PATH, () => older.promise)

    await scrollTo(scroller, 20)
    await scrollTo(scroller, 10)
    scroller.querySelector<HTMLElement>('[data-test="load-older"]')?.click()
    await settle()

    const olderRequests = server.sent('GET', MESSAGES_PATH).filter((request) => request.query.get('before') !== null)
    expect(olderRequests).toHaveLength(1)
    older.resolve(ok({ items: messages(1, 4), nextBefore: null }))
    await settle()
  })
})
