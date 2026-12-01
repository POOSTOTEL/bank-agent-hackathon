package by.bankagent.agent.eval;

import by.bankagent.contracts.llm.FinalKind;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A first move a reference scenario accepts: a tool call or a final message, never both.
 *
 * @param tool      expected tool; null when a final message is expected
 * @param arguments arguments to check, in the matcher notation of {@code scenarios.yaml}; others are not checked
 * @param finalKind expected kind of the final message; null when a tool is expected
 * @param missing   for a clarification: the data the model has to ask for
 */
record ExpectedMove(
        @Nullable String tool, Map<String, Object> arguments, @Nullable FinalKind finalKind, List<String> missing) {

    ExpectedMove {
        arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
        missing = List.copyOf(missing);
    }
}
