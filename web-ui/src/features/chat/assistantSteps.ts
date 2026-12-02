import type { SourceRef, TurnStep } from '@/shared/api/types'
import { ru } from '@/shared/i18n/ru'

/** A step as the client sees it: what the assistant did and what came of it, no internals. */
export interface AssistantStep {
  id: string
  title: string
  /** The step's summary, or the error message when it failed. */
  result: string | null
  sources: SourceRef[]
  failed: boolean
  /** Failed, and nothing ran after it: here the assistant stopped. */
  stopped: boolean
}

type StepLabels = { done: string; failed: string }

const toolLabels: Record<string, StepLabels | undefined> = ru.steps.tool

/** Refusals that ask the user for something rather than report a failure: the turn goes on as a question. */
const EXPECTED_REFUSALS = new Set([
  'PAYMENT_CLARIFICATION_REQUIRED',
  'PAYMENT_DETAILS_MISSING',
  'PAYMENT_ALREADY_PREPARED_IN_TURN',
  'NO_PENDING_PAYMENT',
  'PAYMENT_AMOUNT_IN_OTHER_CURRENCY',
])

/**
 * The actions the assistant actually performed for an answer: its tool calls, in the order they ran.
 * Parsing the request, the answer itself and dialog events are not actions the client asked about,
 * so they are not counted. Tool names, arguments and durations stay in the admin panel.
 */
export function assistantSteps(steps: TurnStep[]): AssistantStep[] {
  const executed = steps
    .filter((step) => step.type === 'TOOL_CALL')
    .sort((left, right) => left.number - right.number)
  return executed.map((step, index) => {
    const refusedAsExpected = step.status === 'FAILED' && EXPECTED_REFUSALS.has(step.error?.code ?? '')
    const failed = step.status === 'FAILED' && !refusedAsExpected
    const labels = (step.tool === null ? undefined : toolLabels[step.tool]) ?? ru.steps.fallback
    return {
      id: step.stepId,
      title: refusedAsExpected ? ru.steps.needsInput : failed ? labels.failed : labels.done,
      result: step.status === 'FAILED' ? (step.error?.message ?? step.summary) : step.summary,
      sources: step.sources,
      failed,
      stopped: failed && index === executed.length - 1,
    }
  })
}
