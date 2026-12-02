import { http } from '@/shared/api/http'
import type { EvalRun, EvalRunList, EvalRunRequest, ModelProfileList } from '@/shared/api/types'

export function listModelProfiles(): Promise<ModelProfileList> {
  return http.get<ModelProfileList>('/models')
}

/** Runs from new to old; their results come without the per-scenario breakdown. */
export function listEvalRuns(): Promise<EvalRunList> {
  return http.get<EvalRunList>('/evals')
}

export function startEvalRun(request: EvalRunRequest): Promise<EvalRun> {
  return http.post<EvalRun>('/evals', request)
}

export function getEvalRun(runId: string): Promise<EvalRun> {
  return http.get<EvalRun>(`/evals/${encodeURIComponent(runId)}`)
}
