<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'

import OverviewPanel from '@/features/overview/components/OverviewPanel.vue'
import OtpDialog from '@/features/payment/components/OtpDialog.vue'
import { usePaymentStore } from '@/features/payment/store/paymentStore'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import SideDrawer from '@/shared/ui/SideDrawer.vue'
import { LAPTOP_MEDIA_QUERY, useMediaQuery } from '@/shared/ui/useMediaQuery'

import { useChatStore } from '../store/chatStore'
import ChatComposer from './ChatComposer.vue'
import ChatList from './ChatList.vue'
import MessageFeed from './MessageFeed.vue'

const chat = useChatStore()
const payments = usePaymentStore()
const isLaptop = useMediaQuery(LAPTOP_MEDIA_QUERY)
const openDrawer = ref<'chats' | 'overview' | null>(null)

onMounted(async () => {
  await chat.loadChats()
  const latest = chat.chats[0]
  if (chat.activeChatId === null && chat.messages.length === 0 && latest !== undefined) {
    await chat.openChat(latest.chatId)
  }
})

watch(isLaptop, (laptop) => {
  if (laptop) {
    openDrawer.value = null
  }
})
</script>

<template>
  <div class="chat-page">
    <aside v-if="isLaptop" class="chat-page__side chat-page__side--left">
      <ChatList />
    </aside>

    <section class="chat-page__main" :aria-label="ru.chat.title">
      <div v-if="!isLaptop" class="chat-page__toolbar">
        <AppButton data-test="open-chats" @click="openDrawer = 'chats'">
          {{ ru.chat.openList }}
        </AppButton>
        <AppButton data-test="open-overview" @click="openDrawer = 'overview'">
          {{ ru.overview.open }}
        </AppButton>
      </div>
      <MessageFeed />
      <div class="chat-page__composer">
        <ChatComposer />
      </div>
    </section>

    <aside v-if="isLaptop" class="chat-page__side chat-page__side--right" :aria-label="ru.overview.title">
      <h2 class="chat-page__side-title">{{ ru.overview.title }}</h2>
      <OverviewPanel />
    </aside>

    <SideDrawer
      v-if="!isLaptop && openDrawer === 'chats'"
      :title="ru.chat.listLabel"
      side="left"
      @close="openDrawer = null"
    >
      <ChatList @navigate="openDrawer = null" />
    </SideDrawer>
    <SideDrawer
      v-if="!isLaptop && openDrawer === 'overview'"
      :title="ru.overview.title"
      side="right"
      @close="openDrawer = null"
    >
      <OverviewPanel />
    </SideDrawer>

    <OtpDialog v-if="payments.otpDialog !== null" />

    <p class="visually-hidden" aria-live="polite" data-test="announcer">{{ chat.announcement }}</p>
  </div>
</template>

<style scoped>
.chat-page {
  display: flex;
  height: 100%;
  min-height: 0;
}

.chat-page__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}

.chat-page__toolbar {
  display: flex;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-4);
  border-bottom: 1px solid var(--color-border);
  background: var(--color-surface);
}

.chat-page__toolbar > * {
  flex: 1;
}

.chat-page__composer {
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
}

.chat-page__side {
  flex: none;
  overflow-y: auto;
  background: var(--color-surface);
}

.chat-page__side--left {
  width: var(--size-sidebar);
  border-right: 1px solid var(--color-border);
}

.chat-page__side--right {
  width: var(--size-overview);
  border-left: 1px solid var(--color-border);
}

.chat-page__side-title {
  padding: var(--space-4) var(--space-4) 0;
  font-size: var(--font-size-lg);
}

@media (min-width: 768px) {
  .chat-page__toolbar {
    justify-content: flex-end;
  }

  .chat-page__toolbar > * {
    flex: none;
  }
}
</style>
