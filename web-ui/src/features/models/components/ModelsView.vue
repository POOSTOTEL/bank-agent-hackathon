<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'

import type { EvalModelResult, EvalRun, FinalKind } from '@/shared/api/types'
import { formatDateTime, formatDuration } from '@/shared/format/datetime'
import { formatMoney } from '@/shared/format/money'
import { ru } from '@/shared/i18n/ru'
import AppButton from '@/shared/ui/AppButton.vue'
import InlineNotice from '@/shared/ui/InlineNotice.vue'

import { useModelsStore } from '../store/modelsStore'

const PERCENT = 100
const DEFAULT_PROFILE_OPTION = ''

const store = useModelsStore()
const selectedProfiles = ref<string[]>([])

const chatProfileOption = computed({
  get: () => store.chatProfile ?? DEFAULT_PROFILE_OPTION,
  set: (value: string) => store.selectChatProfile(value === DEFAULT_PROFILE_OPTION ? null : value),
})
const runInProgress = computed(
  () => store.currentRun?.status === 'QUEUED' || store.currentRun?.status === 'RUNNING',
)

onMounted(async () => {
  await Promise.all([store.loadProfiles(), store.loadRuns()])
  const latest = store.runs[0]
  if (store.currentRun === null && latest !== undefined) {
    await store.openRun(latest.runId)
  }
})
onBeforeUnmount(() => store.stopWatching())

function percent(share: number): string {
  return `${Math.round(share * PERCENT)}%`
}

function cost(result: EvalModelResult): string {
  return result.cost === null ? ru.models.noPrice : formatMoney(result.cost, result.costCurrency)
}

function runLabel(run: EvalRun): string {
  return `${formatDateTime(run.startedAt)} · ${ru.models.runStatus[run.status]} · ${run.profiles.join(', ')}`
}

function outcome(tool: string | null, finalKind: FinalKind | null): string {
  if (tool !== null) {
    return tool
  }
  return finalKind === null ? ru.models.noOutcome : ru.models.finalKind[finalKind]
}
</script>

<template>
  <main class="models">
    <h1 class="models__title">{{ ru.models.title }}</h1>

    <InlineNotice v-if="store.profilesError !== null" retryable @retry="store.loadProfiles()">
      {{ store.profilesError }}
    </InlineNotice>

    <section class="models__panel">
      <h2 class="models__subtitle">{{ ru.models.chatProfileTitle }}</h2>
      <label class="models__field">
        <span>{{ ru.models.chatProfileLabel }}</span>
        <select v-model="chatProfileOption" data-test="chat-profile">
          <option :value="DEFAULT_PROFILE_OPTION">
            {{ ru.models.defaultProfile(store.defaultProfile) }}
          </option>
          <option v-for="profile in store.profiles" :key="profile.id" :value="profile.id">
            {{ profile.id }} · {{ profile.model }}
          </option>
        </select>
      </label>
    </section>

    <section class="models__panel">
      <h2 class="models__subtitle">{{ ru.models.compareTitle }}</h2>
      <p class="models__hint">{{ ru.models.compareHint }}</p>
      <fieldset class="models__profiles">
        <legend class="visually-hidden">{{ ru.models.profilesLegend }}</legend>
        <label v-for="profile in store.profiles" :key="profile.id" class="models__profile">
          <input
            v-model="selectedProfiles"
            type="checkbox"
            :value="profile.id"
            data-test="compare-profile"
          />
          <span>
            <strong>{{ profile.id }}</strong> · {{ profile.model }} ·
            {{ ru.models.toolMode[profile.toolMode] }}
          </span>
        </label>
      </fieldset>
      <InlineNotice v-if="store.startError !== null" data-test="start-error">
        {{ store.startError }}
      </InlineNotice>
      <AppButton
        variant="primary"
        :busy="store.starting"
        :disabled="selectedProfiles.length === 0 || runInProgress"
        data-test="start-comparison"
        @click="store.startComparison(selectedProfiles)"
      >
        {{ ru.models.start }}
      </AppButton>
    </section>

    <section class="models__panel">
      <h2 class="models__subtitle">{{ ru.models.resultsTitle }}</h2>
      <InlineNotice v-if="store.runsError !== null" retryable @retry="store.loadRuns()">
        {{ store.runsError }}
      </InlineNotice>
      <p v-else-if="store.runs.length === 0 && store.currentRun === null" class="models__hint">
        {{ ru.models.noRuns }}
      </p>

      <label v-if="store.runs.length > 0" class="models__field">
        <span>{{ ru.models.runLabel }}</span>
        <select
          :value="store.currentRun?.runId"
          data-test="run-select"
          @change="store.openRun(($event.target as HTMLSelectElement).value)"
        >
          <option v-for="run in store.runs" :key="run.runId" :value="run.runId">
            {{ runLabel(run) }}
          </option>
        </select>
      </label>

      <InlineNotice
        v-if="store.currentRunError !== null && store.currentRun !== null"
        retryable
        @retry="store.openRun(store.currentRun.runId)"
      >
        {{ store.currentRunError }}
      </InlineNotice>

      <template v-if="store.currentRun !== null">
        <p class="models__status" role="status" data-test="run-status">
          {{ ru.models.runStatus[store.currentRun.status] }} ·
          {{ ru.models.scenarioCount(store.currentRun.scenarioCount) }}
        </p>
        <InlineNotice v-if="store.currentRun.failureReason !== null" data-test="run-failure">
          {{ store.currentRun.failureReason }}
        </InlineNotice>

        <table v-if="store.currentRun.results.length > 0" class="models__table" data-test="metrics">
          <caption class="visually-hidden">{{ ru.models.resultsTitle }}</caption>
          <thead>
            <tr>
              <th scope="col">{{ ru.models.columnProfile }}</th>
              <th scope="col">{{ ru.models.columnToolAccuracy }}</th>
              <th scope="col">{{ ru.models.columnArgumentAccuracy }}</th>
              <th scope="col">{{ ru.models.columnLatency }}</th>
              <th scope="col">{{ ru.models.columnTokens }}</th>
              <th scope="col">{{ ru.models.columnCost }}</th>
              <th scope="col">{{ ru.models.columnFailures }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="result in store.currentRun.results" :key="result.profile" data-test="metrics-row">
              <th scope="row" :data-label="ru.models.columnProfile">
                {{ result.profile }}
                <span class="models__model">{{ result.model }}</span>
              </th>
              <td :data-label="ru.models.columnToolAccuracy">{{ percent(result.toolAccuracy) }}</td>
              <td :data-label="ru.models.columnArgumentAccuracy">
                {{ percent(result.argumentAccuracy) }}
              </td>
              <td :data-label="ru.models.columnLatency">
                {{ formatDuration(result.latencyP50Ms) }} / {{ formatDuration(result.latencyP95Ms) }}
              </td>
              <td :data-label="ru.models.columnTokens">
                {{ result.promptTokens }} / {{ result.completionTokens }}
              </td>
              <td :data-label="ru.models.columnCost">{{ cost(result) }}</td>
              <td :data-label="ru.models.columnFailures">{{ result.failures }}</td>
            </tr>
          </tbody>
        </table>

        <details
          v-for="result in store.currentRun.results.filter((item) => item.scenarios.length > 0)"
          :key="result.profile"
          class="models__scenarios"
          data-test="scenarios"
        >
          <summary>{{ ru.models.scenariosTitle(result.profile) }}</summary>
          <ul class="models__scenario-list">
            <li
              v-for="scenario in result.scenarios"
              :key="scenario.scenarioId"
              class="models__scenario"
              :class="{
                'models__scenario--failed': !scenario.toolMatched || !scenario.argumentsMatched,
              }"
              data-test="scenario"
            >
              <p class="models__utterance">{{ scenario.scenarioId }} · {{ scenario.utterance }}</p>
              <p>
                {{ ru.models.expected }}
                {{ outcome(scenario.expectedTool, scenario.expectedFinalKind) }} ·
                {{ ru.models.actual }} {{ outcome(scenario.actualTool, scenario.actualFinalKind) }}
              </p>
              <p>
                {{ scenario.toolMatched ? ru.models.toolMatched : ru.models.toolMismatched }} ·
                {{
                  scenario.argumentsMatched
                    ? ru.models.argumentsMatched
                    : ru.models.argumentsMismatched
                }}
                · {{ formatDuration(scenario.latencyMs) }}
                <template v-if="scenario.errorCode !== null">
                  · {{ ru.models.scenarioError }} {{ scenario.errorCode }}
                </template>
              </p>
            </li>
          </ul>
        </details>
      </template>
    </section>
  </main>
</template>

<style scoped>
.models {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  max-width: 1200px;
  margin: 0 auto;
  padding: var(--space-4);
}

.models__title {
  font-size: var(--font-size-xl);
}

.models__subtitle {
  font-size: var(--font-size-lg);
}

.models__panel {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-surface);
}

.models__panel > * {
  max-width: 100%;
}

.models__hint,
.models__status,
.models__model {
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.models__field {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  width: 100%;
  font-size: var(--font-size-sm);
  color: var(--color-text-muted);
}

.models__field select {
  width: 100%;
  min-height: var(--size-touch);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  background: var(--color-surface);
  color: var(--color-text);
}

.models__profiles {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  margin: 0;
  padding: 0;
  border: 0;
}

.models__profile {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-height: var(--size-touch);
  cursor: pointer;
}

.models__profile input {
  flex: none;
  width: 1.25rem;
  height: 1.25rem;
}

.models__table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--font-size-sm);
}

.models__table thead {
  display: none;
}

.models__table tr {
  display: block;
  margin-bottom: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.models__table th[scope='row'],
.models__table td {
  display: flex;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-1) 0;
  text-align: right;
}

.models__table th[scope='row']::before,
.models__table td::before {
  content: attr(data-label);
  color: var(--color-text-muted);
  font-weight: var(--font-weight-regular);
  text-align: left;
}

.models__model {
  display: block;
  font-weight: var(--font-weight-regular);
}

.models__scenarios {
  width: 100%;
  font-size: var(--font-size-sm);
}

.models__scenarios summary {
  display: flex;
  align-items: center;
  min-height: var(--size-touch);
  width: fit-content;
  color: var(--color-accent);
  font-weight: var(--font-weight-medium);
  cursor: pointer;
}

.models__scenario-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.models__scenario {
  padding: var(--space-3);
  border: 1px solid var(--color-border);
  border-left: var(--space-1) solid var(--color-success);
  border-radius: var(--radius-md);
}

.models__scenario--failed {
  border-left-color: var(--color-danger);
}

.models__utterance {
  font-weight: var(--font-weight-medium);
}

@media (min-width: 768px) {
  .models {
    padding: var(--space-5);
  }

  .models__field {
    max-width: 32rem;
  }

  .models__table thead {
    display: table-header-group;
  }

  .models__table tr {
    display: table-row;
    border: 0;
  }

  .models__table th,
  .models__table th[scope='row'],
  .models__table td {
    display: table-cell;
    padding: var(--space-3);
    border-bottom: 1px solid var(--color-border);
    text-align: left;
    vertical-align: top;
  }

  .models__table thead th {
    color: var(--color-text-muted);
    font-weight: var(--font-weight-medium);
  }

  .models__table th[scope='row']::before,
  .models__table td::before {
    content: none;
  }
}
</style>
