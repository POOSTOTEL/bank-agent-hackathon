<script setup lang="ts">
import { computed, nextTick, ref, useId } from 'vue'

import { formatElapsed } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'

import { useChatStore } from '../store/chatStore'
import { isVoiceRecordingSupported, useVoiceRecorder } from '../voice/useVoiceRecorder'

const MAX_MESSAGE_LENGTH = 4000

const store = useChatStore()
const recorder = useVoiceRecorder((audio) => void store.sendVoiceMessage(audio))
const voiceSupported = isVoiceRecordingSupported()

const draft = ref('')
const input = ref<HTMLTextAreaElement | null>(null)
const inputId = useId()

const canSend = computed(() => draft.value.trim() !== '' && !store.awaitingAgent)

function resizeInput(): void {
  if (input.value !== null) {
    input.value.style.height = 'auto'
    input.value.style.height = `${input.value.scrollHeight}px`
  }
}

async function send(): Promise<void> {
  if (!canSend.value) {
    return
  }
  const text = draft.value
  draft.value = ''
  await nextTick()
  resizeInput()
  await store.sendText(text)
}

function onEnter(event: KeyboardEvent): void {
  // Enter that confirms an input-method composition is not a command to send.
  if (event.shiftKey || event.isComposing) {
    return
  }
  event.preventDefault()
  void send()
}
</script>

<template>
  <div class="composer">
    <p v-if="recorder.error.value !== null" class="composer__error" role="alert" data-test="voice-error">
      {{ recorder.error.value }}
    </p>

    <div v-if="recorder.state.value !== 'idle'" class="composer__recording" data-test="recording">
      <p class="composer__indicator" role="status">
        <span class="composer__dot" aria-hidden="true" />
        <template v-if="recorder.state.value === 'recording'">
          {{ ru.voice.recording }}
          <time class="composer__elapsed">{{ formatElapsed(recorder.elapsedMs.value) }}</time>
        </template>
        <template v-else>{{ ru.voice.requesting }}</template>
      </p>
      <AppButton data-test="voice-cancel" @click="recorder.cancel()">
        {{ ru.voice.cancel }}
      </AppButton>
      <AppButton
        variant="primary"
        :disabled="recorder.state.value !== 'recording'"
        data-test="voice-stop"
        @click="recorder.stop()"
      >
        {{ ru.voice.send }}
      </AppButton>
    </div>

    <form v-else class="composer__form" @submit.prevent="send">
      <label class="visually-hidden" :for="inputId">{{ ru.chat.inputLabel }}</label>
      <textarea
        :id="inputId"
        ref="input"
        v-model="draft"
        class="composer__input"
        rows="1"
        :maxlength="MAX_MESSAGE_LENGTH"
        :placeholder="ru.chat.inputPlaceholder"
        enterkeyhint="send"
        data-test="message-input"
        @input="resizeInput"
        @keydown.enter="onEnter"
      />
      <AppButton
        v-if="voiceSupported"
        class="composer__voice"
        :disabled="store.awaitingAgent"
        :aria-label="ru.voice.start"
        :title="ru.voice.start"
        data-test="voice-start"
        @click="recorder.start()"
      >
        <svg class="composer__icon" viewBox="0 0 24 24" aria-hidden="true">
          <path
            d="M12 15a3 3 0 0 0 3-3V6a3 3 0 0 0-6 0v6a3 3 0 0 0 3 3Zm5-3a5 5 0 0 1-10 0H5a7 7 0 0 0 6 6.900V22h2v-3.100A7 7 0 0 0 19 12Z"
          />
        </svg>
      </AppButton>
      <AppButton variant="primary" type="submit" :disabled="!canSend" data-test="send">
        {{ ru.chat.send }}
      </AppButton>
    </form>
  </div>
</template>

<style scoped>
.composer {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  width: 100%;
  max-width: var(--size-content-max);
  margin: 0 auto;
  padding: var(--space-3) var(--space-4);
  /* The home indicator of a phone must not overlap the controls. */
  padding-bottom: max(var(--space-3), env(safe-area-inset-bottom));
}

.composer__form,
.composer__recording {
  display: flex;
  align-items: flex-end;
  gap: var(--space-2);
}

.composer__recording {
  flex-wrap: wrap;
  align-items: center;
}

.composer__input {
  flex: 1;
  min-width: 0;
  min-height: var(--size-touch);
  max-height: 30vh;
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  resize: none;
}

.composer__icon {
  width: 1.25rem;
  height: 1.25rem;
  fill: currentcolor;
}

.composer__indicator {
  display: flex;
  flex: 1 1 10rem;
  align-items: center;
  gap: var(--space-2);
  min-height: var(--size-touch);
}

.composer__dot {
  width: var(--space-3);
  height: var(--space-3);
  border-radius: var(--radius-pill);
  background: var(--color-danger);
  animation: composer-blink 1s ease-in-out infinite;
}

.composer__elapsed {
  font-variant-numeric: tabular-nums;
  font-weight: var(--font-weight-bold);
}

.composer__error {
  font-size: var(--font-size-sm);
  color: var(--color-danger);
}

@keyframes composer-blink {
  50% {
    opacity: 0.3;
  }
}
</style>
