<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'

import AccountsSheet from '@/features/overview/components/AccountsSheet.vue'
import OtpDialog from '@/features/payment/components/OtpDialog.vue'
import PaymentDraftBar from '@/features/payment/components/PaymentDraftBar.vue'
import PaymentDraftSheet from '@/features/payment/components/PaymentDraftSheet.vue'
import { exitModule } from '@/features/embed/embedMode'
import { useSessionStore } from '@/features/session/store/sessionStore'
import { ru } from '@/shared/i18n/ru'
import BottomSheet from '@/shared/ui/BottomSheet.vue'

import { useChatStore } from '../store/chatStore'
import ChatComposer from './ChatComposer.vue'
import ChatList from './ChatList.vue'
import MessageFeed from './MessageFeed.vue'
import ModuleHeader from './ModuleHeader.vue'

const chat = useChatStore()
const session = useSessionStore()
const openSheet = ref<'history' | 'accounts' | null>(null)

onMounted(async () => {
  await chat.loadChats()
  const latest = chat.chats[0]
  if (chat.activeChatId === null && chat.messages.length === 0 && latest !== undefined) {
    await chat.openChat(latest.chatId)
  }
})

watch(openSheet, (sheet) => {
  if (sheet === 'history') {
    void chat.loadChats()
  }
})

/** Outside the bank's app the module is left by ending the demo session: it frees the client. */
function closeModule(): void {
  exitModule(() => void session.signOut())
}
</script>

<template>
  <div class="chat-page">
    <ModuleHeader
      :client-name="session.session?.clientName || null"
      :new-chat-disabled="chat.awaitingAgent"
      @close="closeModule"
      @open-accounts="openSheet = 'accounts'"
      @open-history="openSheet = 'history'"
      @new-chat="chat.startNewChat()"
    />

    <section class="chat-page__main" :aria-label="ru.chat.title">
      <MessageFeed />
      <div class="chat-page__composer">
        <PaymentDraftBar />
        <ChatComposer />
      </div>
    </section>

    <BottomSheet
      :open="openSheet === 'history'"
      :title="ru.chat.historyTitle"
      @close="openSheet = null"
    >
      <ChatList @navigate="openSheet = null" />
    </BottomSheet>
    <AccountsSheet :open="openSheet === 'accounts'" @close="openSheet = null" />

    <PaymentDraftSheet />
    <OtpDialog />

    <p class="visually-hidden" aria-live="polite" data-test="announcer">{{ chat.announcement }}</p>
  </div>
</template>

<style scoped>
.chat-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.chat-page__main {
  position: relative;
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

/* Sticky inside the column: the field stays at the bottom while the feed above it scrolls. */
.chat-page__composer {
  position: sticky;
  bottom: 0;
}
</style>
