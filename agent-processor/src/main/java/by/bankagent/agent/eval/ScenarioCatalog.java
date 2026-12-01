package by.bankagent.agent.eval;

import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.LlmMessage;
import by.bankagent.contracts.llm.LlmRole;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** The reference scenarios of {@code contracts/reference/scenarios.yaml}, read once from the classpath. */
@Component
class ScenarioCatalog {

    private static final String RESOURCE = "reference/scenarios.yaml";

    private final List<ReferenceScenario> scenarios;

    ScenarioCatalog() {
        this.scenarios = read();
    }

    List<ReferenceScenario> scenarios() {
        return scenarios;
    }

    @SuppressWarnings("unchecked")
    private static List<ReferenceScenario> read() {
        Map<String, Object> document;
        try (InputStream input = new ClassPathResource(RESOURCE).getInputStream()) {
            document = new Yaml(new SafeConstructor(new LoaderOptions())).load(input);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, failure);
        }
        List<Map<String, Object>> entries = (List<Map<String, Object>>) document.get("scenarios");
        return entries.stream().map(ScenarioCatalog::scenario).toList();
    }

    @SuppressWarnings("unchecked")
    private static ReferenceScenario scenario(Map<String, Object> entry) {
        Map<String, Object> expected = (Map<String, Object>) entry.get("expected");
        List<ExpectedMove> moves = new ArrayList<>();
        moves.add(move(expected));
        ((List<Map<String, Object>>) expected.getOrDefault("alternatives", List.of())).forEach(alternative ->
                moves.add(move(alternative)));
        Map<String, Object> conditions = (Map<String, Object>) entry.getOrDefault("when", Map.of());
        List<LlmMessage> history = ((List<Map<String, Object>>) entry.getOrDefault("history", List.of())).stream()
                .map(ScenarioCatalog::historyMessage)
                .toList();
        return new ReferenceScenario(
                (String) entry.get("id"),
                ((Number) entry.get("clientId")).longValue(),
                (String) entry.get("utterance"),
                history,
                Boolean.TRUE.equals(conditions.get("pendingPayment")),
                moves);
    }

    @SuppressWarnings("unchecked")
    private static ExpectedMove move(Map<String, Object> expected) {
        Object finalKind = expected.get("final");
        return new ExpectedMove(
                (String) expected.get("tool"),
                (Map<String, Object>) expected.getOrDefault("arguments", Map.of()),
                finalKind == null ? null : FinalKind.valueOf((String) finalKind),
                (List<String>) expected.getOrDefault("missing", List.of()));
    }

    private static LlmMessage historyMessage(Map<String, Object> message) {
        LlmRole role = switch (ConversationRole.valueOf((String) message.get("role"))) {
            case USER -> LlmRole.USER;
            case AGENT -> LlmRole.ASSISTANT;
            case SYSTEM_EVENT -> LlmRole.SYSTEM_EVENT;
        };
        return new LlmMessage(role, (String) message.get("text"), List.of(), null);
    }
}
