<script setup lang="ts">
import { computed, nextTick, ref, useId } from 'vue'

import { formatElapsed } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import IconMic from '@/shared/ui/icons/IconMic.vue'
import IconSend from '@/shared/ui/icons/IconSend.vue'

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
      <div class="composer__field">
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
        <button
          v-if="voiceSupported"
          type="button"
          class="composer__icon-button"
          :disabled="store.awaitingAgent"
          :aria-label="ru.voice.start"
          :title="ru.voice.start"
          data-test="voice-start"
          @click="recorder.start()"
        >
          <IconMic />
        </button>
      </div>
      <button
        type="submit"
        class="composer__send"
        :disabled="!canSend"
        :aria-label="ru.chat.send"
        :title="ru.chat.send"
        data-test="send"
      >
        <IconSend />
      </button>
    </form>
  </div>
</template>

<style scoped>
.composer {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  /* The home indicator of a phone must not overlap the controls. */
  padding-bottom: max(var(--space-3), env(safe-area-inset-bottom));
  border-top: 1px solid var(--color-border);
  background: var(--color-surface);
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

.composer__field {
  display: flex;
  flex: 1;
  align-items: flex-end;
  min-width: 0;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: var(--color-surface-muted);
}

.composer__field:focus-within {
  border-color: var(--color-accent);
  box-shadow: 0 0 0 1px var(--color-accent);
}

.composer__input {
  flex: 1;
  min-width: 0;
  min-height: var(--size-touch);
  max-height: 30vh;
  padding: var(--space-2) var(--space-4);
  /* 16px and more: iOS Safari does not zoom the page when the field gets focus. */
  font-size: var(--font-size-md);
  line-height: var(--line-height-base);
  border: 0;
  border-radius: var(--radius-lg);
  background: transparent;
  resize: none;
}

.composer__input:focus-visible {
  outline: none;
}

.composer__icon-button,
.composer__send {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: var(--size-touch);
  height: var(--size-touch);
  border: 0;
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.composer__icon-button {
  background: transparent;
  color: var(--color-text-muted);
}

.composer__icon-button:hover:not(:disabled) {
  color: var(--color-accent-text);
}

.composer__send {
  background: var(--gradient-accent);
  color: var(--color-text-on-accent);
}

.composer__icon-button:disabled,
.composer__send:disabled {
  opacity: 0.45;
  cursor: not-allowed;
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
