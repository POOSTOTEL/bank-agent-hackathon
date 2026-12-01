package by.bankagent.agent.eval;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.contracts.agent.EvalModelResult;
import by.bankagent.contracts.agent.EvalScenarioResult;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.llm.ModelProfile;
import by.bankagent.contracts.llm.ToolMode;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvalMetricsTest {

    private static final ModelProfile PRICED = new ModelProfile(
            "default", "deepseek-flash", ToolMode.NATIVE, Money.parse("0.50"), Money.parse("1.50"), "USD");
    private static final ModelProfile UNPRICED = new ModelProfile("stub", "stub-model", ToolMode.NATIVE, null, null, null);

    @Test
    void countsSharesOfMatchedMovesAndArgumentsOverAllScenarios() {
        List<ScenarioOutcome> outcomes = List.of(
                succeeded("a", true, true, 100),
                succeeded("b", true, false, 200),
                succeeded("c", false, false, 300),
                failed("d", 5_000));

        EvalModelResult result = EvalMetrics.summarize(PRICED, outcomes);

        assertThat(result.profile()).isEqualTo("default");
        assertThat(result.model()).isEqualTo("deepseek-flash");
        assertThat(result.scenarioCount()).isEqualTo(4);
        assertThat(result.toolAccuracy()).isEqualTo(0.5);
        assertThat(result.argumentAccuracy()).isEqualTo(0.25);
        assertThat(result.failures()).isEqualTo(1);
        assertThat(result.scenarios()).extracting(EvalScenarioResult::scenarioId).containsExactly("a", "b", "c", "d");
    }

    @Test
    void percentilesUseNearestRankAndIgnoreFailedSteps() {
        List<ScenarioOutcome> outcomes = List.of(
                succeeded("a", true, true, 400),
                succeeded("b", true, true, 100),
                succeeded("c", true, true, 300),
                succeeded("d", true, true, 200),
                failed("e", 60_000));

        EvalModelResult result = EvalMetrics.summarize(PRICED, outcomes);

        assertThat(result.latencyP50Ms()).isEqualTo(200);
        assertThat(result.latencyP95Ms()).isEqualTo(400);
    }

    @Test
    void singleLatencyIsBothPercentiles() {
        EvalModelResult result = EvalMetrics.summarize(PRICED, List.of(succeeded("a", true, true, 700)));

        assertThat(result.latencyP50Ms()).isEqualTo(700);
        assertThat(result.latencyP95Ms()).isEqualTo(700);
    }

    @Test
    void sumsTokensAndPricesThemPerMillion() {
        List<ScenarioOutcome> outcomes = List.of(
                new ScenarioOutcome(scenario("a", true, true, 100, null), 1_000, 200),
                new ScenarioOutcome(scenario("b", true, true, 100, null), 3_000, 600));

        EvalModelResult result = EvalMetrics.summarize(PRICED, outcomes);

        assertThat(result.promptTokens()).isEqualTo(4_000);
        assertThat(result.completionTokens()).isEqualTo(800);
        // 4000 * 0.50 / 1e6 + 800 * 1.50 / 1e6 = 0.002 + 0.0012
        assertThat(result.cost()).isEqualTo(Money.parse("0.0032"));
        assertThat(result.costCurrency()).isEqualTo("USD");
    }

    @Test
    void costIsUnknownWhenTheProfileHasNoPrices() {
        EvalModelResult result = EvalMetrics.summarize(UNPRICED, List.of(succeeded("a", true, true, 100)));

        assertThat(result.cost()).isNull();
        assertThat(result.costCurrency()).isNull();
        assertThat(result.promptTokens()).isEqualTo(100);
    }

    @Test
    void runWhereEveryStepFailedHasZeroSharesAndLatencies() {
        EvalModelResult result = EvalMetrics.summarize(UNPRICED, List.of(failed("a", 100), failed("b", 200)));

        assertThat(result.toolAccuracy()).isZero();
        assertThat(result.argumentAccuracy()).isZero();
        assertThat(result.latencyP50Ms()).isZero();
        assertThat(result.latencyP95Ms()).isZero();
        assertThat(result.failures()).isEqualTo(2);
    }

    @Test
    void emptyRunHasZeroShares() {
        EvalModelResult result = EvalMetrics.summarize(UNPRICED, List.of());

        assertThat(result.scenarioCount()).isZero();
        assertThat(result.toolAccuracy()).isZero();
        assertThat(result.argumentAccuracy()).isZero();
    }

    private static ScenarioOutcome succeeded(String id, boolean toolMatched, boolean argumentsMatched, long latencyMs) {
        return new ScenarioOutcome(scenario(id, toolMatched, argumentsMatched, latencyMs, null), 100, 20);
    }

    private static ScenarioOutcome failed(String id, long latencyMs) {
        return new ScenarioOutcome(scenario(id, false, false, latencyMs, "LLM_UNAVAILABLE"), 0, 0);
    }

    private static EvalScenarioResult scenario(
            String id, boolean toolMatched, boolean argumentsMatched, long latencyMs, String errorCode) {
        return new EvalScenarioResult(id, "utterance " + id, "get_balances", null, toolMatched ? "get_balances" : null,
                null, toolMatched, argumentsMatched, latencyMs, errorCode);
    }
}
