package by.bankagent.agent.tool;

import by.bankagent.contracts.agent.tool.AgentTool;

/**
 * Executes one tool. A failed call of a dependency is thrown as {@code ApiException};
 * {@link ToolExecutor} turns it into an error result for the model.
 *
 * @param <P> the parameter record named by {@link AgentTool#parametersType()}
 */
interface ToolHandler<P extends Record> {

    AgentTool tool();

    ToolOutcome execute(P parameters, ToolCallContext context);
}
