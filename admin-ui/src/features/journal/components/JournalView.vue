<script setup lang="ts">
import { onMounted, reactive } from 'vue'

import { AUDIT_EVENT_TYPES } from '@/shared/api/types'
import { formatDateTime } from '@/shared/format/datetime'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { isConfirmationEvent } from '../eventSummary'
import { EMPTY_JOURNAL_FILTERS, useJournalStore, type JournalFilters } from '../store/journalStore'
import EventDetails from './EventDetails.vue'

const store = useJournalStore()
const form = reactive<JournalFilters>({ ...store.filters })

onMounted(() => {
  void store.applyFilters(form)
})

function resetFilters(): void {
  Object.assign(form, EMPTY_JOURNAL_FILTERS)
  void store.applyFilters(form)
}
</script>

<template>
  <section class="journal">
    <h1 class="journal__title">{{ ru.journal.title }}</h1>

    <form class="journal__filters" @submit.prevent="store.applyFilters(form)">
      <label class="journal__field">
        <span>{{ ru.journal.filterType }}</span>
        <select v-model="form.type" data-test="filter-type">
          <option value="">{{ ru.journal.allTypes }}</option>
          <option v-for="type in AUDIT_EVENT_TYPES" :key="type" :value="type">
            {{ ru.journal.type[type] }}
          </option>
        </select>
      </label>
      <label class="journal__field">
        <span>{{ ru.journal.filterClient }}</span>
        <input v-model="form.clientId" type="text" data-test="filter-client" />
      </label>
      <label class="journal__field">
        <span>{{ ru.journal.filterChat }}</span>
        <input v-model="form.chatId" type="text" data-test="filter-chat" />
      </label>
      <label class="journal__field">
        <span>{{ ru.journal.filterTurn }}</span>
        <input v-model="form.turnId" type="text" data-test="filter-turn" />
      </label>
      <label class="journal__field">
        <span>{{ ru.journal.filterTrace }}</span>
        <input v-model="form.traceId" type="text" data-test="filter-trace" />
      </label>
      <label class="journal__field">
        <span>{{ ru.journal.filterFrom }}</span>
        <input v-model="form.from" type="datetime-local" data-test="filter-from" />
      </label>
      <label class="journal__field">
        <span>{{ ru.journal.filterTo }}</span>
        <input v-model="form.to" type="datetime-local" data-test="filter-to" />
      </label>
      <div class="journal__filter-actions">
        <AppButton variant="primary" type="submit" data-test="filter-apply">
          {{ ru.journal.apply }}
        </AppButton>
        <AppButton data-test="filter-reset" @click="resetFilters">{{ ru.journal.reset }}</AppButton>
      </div>
    </form>

    <p v-if="!store.loading && store.error === null && store.events.length === 0" class="journal__empty">
      {{ ru.journal.empty }}
    </p>

    <table v-if="store.events.length > 0" class="journal__table">
      <caption class="visually-hidden">{{ ru.journal.title }}</caption>
      <thead>
        <tr>
          <th scope="col">{{ ru.journal.columnTime }}</th>
          <th scope="col">{{ ru.journal.columnType }}</th>
          <th scope="col">{{ ru.journal.columnService }}</th>
          <th scope="col">{{ ru.journal.columnDetails }}</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="event in store.events"
          :key="event.eventId"
          :class="{
            'journal__row--confirmation': isConfirmationEvent(event.type),
            'journal__row--confirmed': event.type === 'PAYMENT_CONFIRMED',
          }"
          data-test="journal-row"
        >
          <td :data-label="ru.journal.columnTime">
            <time :datetime="event.occurredAt">{{ formatDateTime(event.occurredAt) }}</time>
          </td>
          <td :data-label="ru.journal.columnType">
            <span class="journal__type">{{ ru.journal.type[event.type] }}</span>
            <span v-if="isConfirmationEvent(event.type)" class="journal__mark" data-test="journal-mark">
              {{ ru.journal.confirmationMark }}
            </span>
          </td>
          <td :data-label="ru.journal.columnService">{{ event.service }}</td>
          <td :data-label="ru.journal.columnDetails">
            <EventDetails :event="event" />
          </td>
        </tr>
      </tbody>
    </table>

    <p v-if="store.loading" class="journal__empty" role="status">{{ ru.common.loading }}</p>
    <InlineNotice v-if="store.error !== null" retryable data-test="journal-error" @retry="store.retry()">
      {{ store.error }}
    </InlineNotice>
    <AppButton
      v-if="store.nextCursor !== null && store.error === null"
      :busy="store.loading"
      data-test="journal-more"
      @click="store.loadMore()"
    >
      {{ ru.journal.loadMore }}
    </AppButton>
  </section>
</template>

<style scoped>
.journal {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.journal__title {
  font-size: var(--font-size-xl);
}

.journal__filters {
  display: grid;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.journal__field {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.journal__field select,
.journal__field input {
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  color: var(--color-text);
}

.journal__filter-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: var(--space-2);
}

.journal__empty {
  color: var(--color-text-muted);
}

.journal__table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--font-size-sm);
}

.journal__table thead {
  display: none;
}

.journal__table tr {
  display: block;
  margin-bottom: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-left: var(--space-1) solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.journal__table td {
  display: block;
  padding: var(--space-1) 0;
}

.journal__table td::before {
  content: attr(data-label);
  display: block;
  font-size: var(--font-size-xs);
  color: var(--color-text-muted);
}

.journal__table .journal__row--confirmation {
  border-left-color: var(--color-warning);
  background: var(--color-warning-soft);
}

.journal__table .journal__row--confirmed {
  border-left-color: var(--color-success);
  background: var(--color-success-soft);
}

.journal__type {
  font-weight: var(--font-weight-medium);
}

.journal__mark {
  display: inline-block;
  margin-left: var(--space-2);
  padding: 0 var(--space-2);
  border: 1px solid currentcolor;
  border-radius: var(--radius-pill);
  font-size: var(--font-size-xs);
}

@media (min-width: 768px) {
  .journal__filters {
    grid-template-columns: repeat(2, 1fr);
  }

  .journal__filter-actions {
    grid-column: 1 / -1;
  }

  .journal__table thead {
    display: table-header-group;
  }

  .journal__table tr {
    display: table-row;
    border: 0;
  }

  .journal__table th,
  .journal__table td {
    display: table-cell;
    padding: var(--space-3);
    border-bottom: 1px solid var(--color-border);
    text-align: left;
    vertical-align: top;
  }

  .journal__table th {
    color: var(--color-text-muted);
    font-weight: var(--font-weight-medium);
    white-space: nowrap;
  }

  .journal__table td::before {
    content: none;
  }

  .journal__table td:first-child {
    border-left: var(--space-1) solid transparent;
    white-space: nowrap;
  }

  .journal__table .journal__row--confirmation td:first-child {
    border-left-color: var(--color-warning);
  }

  .journal__table .journal__row--confirmed td:first-child {
    border-left-color: var(--color-success);
  }
}

@media (min-width: 1280px) {
  .journal__filters {
    grid-template-columns: repeat(4, 1fr);
  }

  .journal__filter-actions {
    grid-column: auto;
  }
}
</style>
