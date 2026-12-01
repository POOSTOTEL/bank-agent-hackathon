package by.bankagent.agent.eval;

/**
 * How a model's first move compares with a scenario.
 *
 * @param moveMatched      the model made the expected move or one of its alternatives
 * @param argumentsMatched the listed arguments of such a move also match
 */
record MoveVerdict(boolean moveMatched, boolean argumentsMatched) {
}
