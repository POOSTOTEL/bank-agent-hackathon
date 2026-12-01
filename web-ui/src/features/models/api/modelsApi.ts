import { apiRequest } from '@/shared/api/http'
import type { EvalRun, EvalRunList, EvalRunRequest, ModelProfileList } from '@/shared/api/types'

export function listModelProfiles(): Promise<ModelProfileList> {
  return apiRequest<ModelProfileList>('GET', '/models')
}

/** Runs from new to old; their results come without the per-scenario breakdown. */
export function listEvalRuns(): Promise<EvalRunList> {
  return apiRequest<EvalRunList>('GET', '/evals')
}

export function startEvalRun(request: EvalRunRequest): Promise<EvalRun> {
  return apiRequest<EvalRun>('POST', '/evals', { json: request })
}

export function getEvalRun(runId: string): Promise<EvalRun> {
  return apiRequest<EvalRun>('GET', `/evals/${encodeURIComponent(runId)}`)
}
