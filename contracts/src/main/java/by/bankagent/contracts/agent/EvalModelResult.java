package by.bankagent.contracts.agent;

import java.util.List;

import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * Metrics of one model profile over the reference scenarios.
 *
 * @param toolAccuracy     share of scenarios with the expected first move, from 0 to 1
 * @param argumentAccuracy share of scenarios with the expected arguments, from 0 to 1
 * @param cost             price of all calls by the profile's token prices; null when the prices are unknown
 * @param failures         scenarios in which the step ended with an error
 * @param scenarios        per-scenario breakdown; empty in the list of runs
 */
public record EvalModelResult(
        String profile,
        String model,
        int scenarioCount,
        double toolAccuracy,
        double argumentAccuracy,
        long latencyP50Ms,
        long latencyP95Ms,
        long promptTokens,
        long completionTokens,
        @Nullable Money cost,
        @Nullable String costCurrency,
        int failures,
        List<EvalScenarioResult> scenarios) {

    public EvalModelResult {
        scenarios = List.copyOf(scenarios);
    }
}
