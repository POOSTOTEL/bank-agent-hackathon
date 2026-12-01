package by.bankagent.agent.eval;

import by.bankagent.contracts.agent.EvalModelResult;
import by.bankagent.contracts.agent.EvalScenarioResult;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.llm.ModelProfile;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Aggregates the scenario results of one model profile into the comparison metrics. */
final class EvalMetrics {

    private static final BigDecimal TOKENS_PER_PRICE_UNIT = BigDecimal.valueOf(1_000_000);
    private static final int COST_SCALE = 6;
    private static final double MEDIAN = 0.50;
    private static final double P95 = 0.95;

    private EvalMetrics() {
    }

    static EvalModelResult summarize(ModelProfile profile, List<ScenarioOutcome> outcomes) {
        List<EvalScenarioResult> results = outcomes.stream().map(ScenarioOutcome::result).toList();
        long promptTokens = outcomes.stream().mapToLong(ScenarioOutcome::promptTokens).sum();
        long completionTokens = outcomes.stream().mapToLong(ScenarioOutcome::completionTokens).sum();
        List<Long> latencies = results.stream()
                .filter(result -> result.errorCode() == null)
                .map(EvalScenarioResult::latencyMs)
                .sorted()
                .toList();
        Money cost = cost(profile, promptTokens, completionTokens);
        return new EvalModelResult(
                profile.id(),
                profile.model(),
                results.size(),
                share(results.stream().filter(EvalScenarioResult::toolMatched).count(), results.size()),
                share(results.stream().filter(EvalScenarioResult::argumentsMatched).count(), results.size()),
                percentile(latencies, MEDIAN),
                percentile(latencies, P95),
                promptTokens,
                completionTokens,
                cost,
                cost == null ? null : profile.priceCurrency(),
                (int) results.stream().filter(result -> result.errorCode() != null).count(),
                results);
    }

    private static double share(long matched, int total) {
        return total == 0 ? 0 : (double) matched / total;
    }

    /** Nearest-rank percentile of latencies sorted in ascending order; zero when no step succeeded. */
    private static long percentile(List<Long> sorted, double quantile) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int rank = (int) Math.ceil(quantile * sorted.size());
        return sorted.get(Math.max(rank, 1) - 1);
    }

    /** Null when the profile does not state both token prices. */
    private static @Nullable Money cost(ModelProfile profile, long promptTokens, long completionTokens) {
        Money inputPrice = profile.inputPricePerMillionTokens();
        Money outputPrice = profile.outputPricePerMillionTokens();
        if (inputPrice == null || outputPrice == null) {
            return null;
        }
        BigDecimal total = inputPrice.amount().multiply(BigDecimal.valueOf(promptTokens))
                .add(outputPrice.amount().multiply(BigDecimal.valueOf(completionTokens)));
        return new Money(total.divide(TOKENS_PER_PRICE_UNIT, COST_SCALE, RoundingMode.HALF_UP));
    }
}
