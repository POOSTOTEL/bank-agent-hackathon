package by.bankagent.agent.eval;

import by.bankagent.contracts.agent.EvalScenarioResult;

/** The result of one scenario on one model together with the tokens the step used. */
record ScenarioOutcome(EvalScenarioResult result, int promptTokens, int completionTokens) {
}
