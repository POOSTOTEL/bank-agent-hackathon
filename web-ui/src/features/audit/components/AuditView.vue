<script setup lang="ts">
import { onMounted, reactive } from 'vue'

import { useChatStore } from '@/features/chat/store/chatStore'
import { AUDIT_EVENT_TYPES } from '@/shared/api/types'
import { formatDateTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { isConfirmationEvent, payloadEntries, summarizeAuditEvent } from '../auditSummary'
import { EMPTY_AUDIT_FILTERS, useAuditStore, type AuditFilters } from '../store/auditStore'

const store = useAuditStore()
const chats = useChatStore()
const form = reactive<AuditFilters>({ ...store.filters })

onMounted(() => {
  void store.applyFilters(form)
  if (chats.chats.length === 0) {
    void chats.loadChats()
  }
})

function resetFilters(): void {
  Object.assign(form, EMPTY_AUDIT_FILTERS)
  void store.applyFilters(form)
}
</script>

<template>
  <main class="audit">
    <h1 class="audit__title">{{ ru.audit.title }}</h1>

    <form class="audit__filters" @submit.prevent="store.applyFilters(form)">
      <label class="audit__field">
        <span>{{ ru.audit.filterType }}</span>
        <select v-model="form.type" data-test="filter-type">
          <option value="">{{ ru.audit.allTypes }}</option>
          <option v-for="type in AUDIT_EVENT_TYPES" :key="type" :value="type">
            {{ ru.audit.type[type] }}
          </option>
        </select>
      </label>
      <label class="audit__field">
        <span>{{ ru.audit.filterChat }}</span>
        <select v-model="form.chatId" data-test="filter-chat">
          <option value="">{{ ru.audit.allChats }}</option>
          <option v-for="chat in chats.chats" :key="chat.chatId" :value="chat.chatId">
            {{ chat.title === '' ? ru.chat.untitled : chat.title }}
          </option>
        </select>
      </label>
      <label class="audit__field">
        <span>{{ ru.audit.filterFrom }}</span>
        <input v-model="form.from" type="datetime-local" data-test="filter-from" />
      </label>
      <label class="audit__field">
        <span>{{ ru.audit.filterTo }}</span>
        <input v-model="form.to" type="datetime-local" data-test="filter-to" />
      </label>
      <div class="audit__filter-actions">
        <AppButton variant="primary" type="submit" data-test="filter-apply">
          {{ ru.audit.apply }}
        </AppButton>
        <AppButton data-test="filter-reset" @click="resetFilters">{{ ru.audit.reset }}</AppButton>
      </div>
    </form>

    <p v-if="!store.loading && store.error === null && store.events.length === 0" class="audit__empty">
      {{ ru.audit.empty }}
    </p>

    <table v-if="store.events.length > 0" class="audit__table">
      <caption class="visually-hidden">{{ ru.audit.title }}</caption>
      <thead>
        <tr>
          <th scope="col">{{ ru.audit.columnTime }}</th>
          <th scope="col">{{ ru.audit.columnType }}</th>
          <th scope="col">{{ ru.audit.columnService }}</th>
          <th scope="col">{{ ru.audit.columnDetails }}</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="event in store.events"
          :key="event.eventId"
          :class="{
            'audit__row--confirmation': isConfirmationEvent(event.type),
            'audit__row--confirmed': event.type === 'PAYMENT_CONFIRMED',
          }"
          data-test="audit-row"
        >
          <td :data-label="ru.audit.columnTime">
            <time :datetime="event.occurredAt">{{ formatDateTime(event.occurredAt) }}</time>
          </td>
          <td :data-label="ru.audit.columnType">
            <span class="audit__type">{{ ru.audit.type[event.type] }}</span>
            <span v-if="isConfirmationEvent(event.type)" class="audit__mark" data-test="audit-mark">
              {{ ru.audit.confirmationMark }}
            </span>
          </td>
          <td :data-label="ru.audit.columnService">{{ event.service }}</td>
          <td :data-label="ru.audit.columnDetails">
            <p>{{ summarizeAuditEvent(event) }}</p>
            <details class="audit__payload">
              <summary>{{ ru.audit.payload }}</summary>
              <dl>
                <div v-for="entry in payloadEntries(event.payload)" :key="entry.name">
                  <dt>{{ entry.name }}</dt>
                  <dd>{{ entry.value }}</dd>
                </div>
                <div v-if="event.chatId !== null">
                  <dt>chatId</dt>
                  <dd>{{ event.chatId }}</dd>
                </div>
                <div v-if="event.turnId !== null">
                  <dt>turnId</dt>
                  <dd>{{ event.turnId }}</dd>
                </div>
                <div v-if="event.traceId !== null">
                  <dt>traceId</dt>
                  <dd>{{ event.traceId }}</dd>
                </div>
              </dl>
            </details>
          </td>
        </tr>
      </tbody>
    </table>

    <p v-if="store.loading" class="audit__empty" role="status">{{ ru.common.loading }}</p>
    <InlineNotice v-if="store.error !== null" retryable data-test="audit-error" @retry="store.retry()">
      {{ store.error }}
    </InlineNotice>
    <AppButton
      v-if="store.nextCursor !== null && store.error === null"
      :busy="store.loading"
      data-test="audit-more"
      @click="store.loadMore()"
    >
      {{ ru.audit.loadMore }}
    </AppButton>
  </main>
</template>

<style scoped>
.audit {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  max-width: 1200px;
  margin: 0 auto;
  padding: var(--space-4);
}

.audit__title {
  font-size: var(--font-size-xl);
}

.audit__filters {
  display: grid;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.audit__field {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.audit__field select,
.audit__field input {
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  color: var(--color-text);
}

.audit__filter-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: var(--space-2);
}

.audit__empty {
  color: var(--color-text-muted);
}

.audit__table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--font-size-sm);
}

.audit__table thead {
  display: none;
}

.audit__table tr {
  display: block;
  margin-bottom: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-left: var(--space-1) solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.audit__table td {
  display: block;
  padding: var(--space-1) 0;
}

.audit__table td::before {
  content: attr(data-label);
  display: block;
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.audit__table .audit__row--confirmation {
  border-left-color: var(--color-warning);
  background: var(--color-warning-soft);
}

.audit__table .audit__row--confirmed {
  border-left-color: var(--color-success);
  background: var(--color-success-soft);
}

.audit__type {
  font-weight: var(--font-weight-medium);
}

.audit__mark {
  display: inline-block;
  margin-left: var(--space-2);
  padding: 0 var(--space-2);
  border: 1px solid currentcolor;
  border-radius: var(--radius-pill);
  font-size: var(--font-size-xs);
}

.audit__payload summary {
  display: flex;
  align-items: center;
  min-height: var(--size-touch);
  width: fit-content;
  color: var(--color-accent);
  cursor: pointer;
}

.audit__payload dl {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-family: var(--font-family-mono);
  font-size: var(--font-size-xs);
}

.audit__payload dt {
  color: var(--color-text-muted);
}

@media (min-width: 768px) {
  .audit {
    padding: var(--space-5);
  }

  .audit__filters {
    grid-template-columns: repeat(2, 1fr);
  }

  .audit__filter-actions {
    grid-column: 1 / -1;
  }

  .audit__table thead {
    display: table-header-group;
  }

  .audit__table tr {
    display: table-row;
    border: 0;
  }

  .audit__table th,
  .audit__table td {
    display: table-cell;
    padding: var(--space-3);
    border-bottom: 1px solid var(--color-border);
    text-align: left;
    vertical-align: top;
  }

  .audit__table th {
    color: var(--color-text-muted);
    font-weight: var(--font-weight-medium);
    white-space: nowrap;
  }

  .audit__table td::before {
    content: none;
  }

  .audit__table td:first-child {
    border-left: var(--space-1) solid transparent;
    white-space: nowrap;
  }

  .audit__table .audit__row--confirmation td:first-child {
    border-left-color: var(--color-warning);
  }

  .audit__table .audit__row--confirmed td:first-child {
    border-left-color: var(--color-success);
  }

  .audit__payload dl div {
    display: flex;
    gap: var(--space-2);
  }

  .audit__payload dt::after {
    content: ':';
  }
}

@media (min-width: 1280px) {
  .audit__filters {
    grid-template-columns: repeat(4, 1fr) auto;
  }

  .audit__filter-actions {
    grid-column: auto;
  }
}
</style>
