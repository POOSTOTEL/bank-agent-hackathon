import { defineStore } from 'pinia'
import { ref } from 'vue'

import { describeError } from '@/shared/api/http'
import type { EvalRun, ModelProfile } from '@/shared/api/types'

import { getEvalRun, listEvalRuns, listModelProfiles, startEvalRun } from '../api/modelsApi'

export const EVAL_POLL_INTERVAL_MS = 3000

function inProgress(run: EvalRun): boolean {
  return run.status === 'QUEUED' || run.status === 'RUNNING'
}

export const useModelsStore = defineStore('models', () => {
  const profiles = ref<ModelProfile[]>([])
  const defaultProfile = ref<string | null>(null)
  const profilesError = ref<string | null>(null)
  /** Profile for the agent's turns in the chat; `null` leaves the choice to the facade default. */
  const chatProfile = ref<string | null>(null)
  const runs = ref<EvalRun[]>([])
  const runsError = ref<string | null>(null)
  const currentRun = ref<EvalRun | null>(null)
  const currentRunError = ref<string | null>(null)
  const starting = ref(false)
  const startError = ref<string | null>(null)

  let pollTimer: number | undefined
  let watchedRunId: string | null = null

  async function loadProfiles(): Promise<void> {
    profilesError.value = null
    try {
      const list = await listModelProfiles()
      profiles.value = list.items
      defaultProfile.value = list.defaultProfile
    } catch (error) {
      profilesError.value = describeError(error)
    }
  }

  function selectChatProfile(profileId: string | null): void {
    chatProfile.value = profileId
  }

  async function loadRuns(): Promise<void> {
    runsError.value = null
    try {
      runs.value = (await listEvalRuns()).items
    } catch (error) {
      runsError.value = describeError(error)
    }
  }

  async function startComparison(profileIds: string[]): Promise<void> {
    if (starting.value || profileIds.length === 0) {
      return
    }
    starting.value = true
    startError.value = null
    try {
      const run = await startEvalRun({ profiles: profileIds })
      runs.value = [run, ...runs.value]
      showRun(run)
    } catch (error) {
      startError.value = describeError(error)
    } finally {
      starting.value = false
    }
  }

  /** Loads a run with its per-scenario breakdown and follows it until it finishes. */
  async function openRun(runId: string): Promise<void> {
    stopWatching()
    watchedRunId = runId
    await refreshWatchedRun(runId)
  }

  function showRun(run: EvalRun): void {
    stopWatching()
    watchedRunId = run.runId
    currentRun.value = run
    currentRunError.value = null
    scheduleRefresh(run)
  }

  function scheduleRefresh(run: EvalRun): void {
    if (inProgress(run)) {
      pollTimer = window.setTimeout(() => void refreshWatchedRun(run.runId), EVAL_POLL_INTERVAL_MS)
    }
  }

  async function refreshWatchedRun(runId: string): Promise<void> {
    try {
      const run = await getEvalRun(runId)
      if (watchedRunId !== runId) {
        return
      }
      currentRun.value = run
      currentRunError.value = null
      runs.value = runs.value.map((known) =>
        known.runId === run.runId ? { ...run, results: withoutScenarios(run) } : known,
      )
      scheduleRefresh(run)
    } catch (error) {
      if (watchedRunId === runId) {
        currentRunError.value = describeError(error)
      }
    }
  }

  function withoutScenarios(run: EvalRun): EvalRun['results'] {
    return run.results.map((result) => ({ ...result, scenarios: [] }))
  }

  function stopWatching(): void {
    window.clearTimeout(pollTimer)
    watchedRunId = null
  }

  function reset(): void {
    stopWatching()
    profiles.value = []
    defaultProfile.value = null
    profilesError.value = null
    chatProfile.value = null
    runs.value = []
    runsError.value = null
    currentRun.value = null
    currentRunError.value = null
    starting.value = false
    startError.value = null
  }

  return {
    profiles,
    defaultProfile,
    profilesError,
    chatProfile,
    runs,
    runsError,
    currentRun,
    currentRunError,
    starting,
    startError,
    loadProfiles,
    selectChatProfile,
    loadRuns,
    startComparison,
    openRun,
    stopWatching,
    reset,
  }
})
