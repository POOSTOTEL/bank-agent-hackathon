import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import ModuleHeader from './ModuleHeader.vue'

function header(clientName: string | null) {
  return mount(ModuleHeader, { props: { clientName, newChatDisabled: false } })
}

describe('ModuleHeader', () => {
  it('showsClientNameWhenKnown', () => {
    expect(header('ИП Демо').find('[data-test="client-name"]').exists()).toBe(true)
  })

  it.each([null, ''])('hidesClientLineWhenNameIs%j', (name) => {
    expect(header(name).find('[data-test="client-name"]').exists()).toBe(false)
  })
})
