package by.bankagent.contracts.reference;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.support.Components;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

class ReferenceScenariosTest {

    private static final int MIN_SCENARIOS = 40;
    private static final int MIN_FULL_CHAINS = 12;
    private static final Set<String> KINDS =
            Set.of("complete", "incomplete", "ambiguous", "jargon", "confirmation", "error", "why", "other");
    private static final Set<Long> DEMO_CLIENTS = Set.of(
            2000000020L, 2000000021L, 2000000022L, 2000000023L, 2000000024L,
            2000000030L, 2000000031L, 2000000032L, 2000000033L, 2000000034L);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]*)}");
    private static final Pattern STEP_REFERENCE = Pattern.compile("steps\\[(\\d+)]\\.(data|error|suggestions|sources)\\b.*");
    private static final Pattern STEP_PATH = Pattern.compile("steps\\[(\\d+)]\\.data\\..+");
    private static final Pattern DATE_PLACEHOLDER = Pattern.compile(
            "today([+-]\\d+d)?|monthStart|monthEnd|prevMonthStart|prevMonthEnd|yearStart");

    private static List<JsonNode> scenarios;

    @BeforeAll
    static void loadScenarios() throws IOException {
        try (InputStream stream = ReferenceScenariosTest.class.getResourceAsStream("/reference/scenarios.yaml")) {
            assertThat(stream).as("scenarios.yaml is packaged into the contracts jar").isNotNull();
            JsonNode root = new YAMLMapper().readTree(stream);
            assertThat(root.get("version").asInt()).isEqualTo(1);
            scenarios = new ArrayList<>(root.get("scenarios").values());
        }
    }

    @Test
    void holdsAtLeastFortyScenariosWithUniqueIds() {
        assertThat(scenarios).hasSizeGreaterThanOrEqualTo(MIN_SCENARIOS);
        assertThat(scenarios).extracting(scenario -> text(scenario, "id")).doesNotHaveDuplicates();
    }

    @Test
    void coversAllSevenOperationsOfTheAssignment() {
        assertThat(scenarios.stream().map(scenario -> scenario.get("operation").asInt()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7);
    }

    @Test
    void coversEveryKindOfRequest() {
        assertThat(scenarios.stream().map(scenario -> text(scenario, "kind")).collect(Collectors.toSet()))
                .isEqualTo(KINDS);
    }

    @Test
    void everyScenarioNamesADemoClientAndAnUtterance() {
        assertThat(scenarios).allSatisfy(scenario -> {
            assertThat(DEMO_CLIENTS).as(text(scenario, "id")).contains(scenario.get("clientId").asLong());
            assertThat(text(scenario, "utterance")).isNotBlank();
        });
    }

    @Test
    void everyExpectedMoveIsAKnownToolWithKnownArgumentsOrAFinalMessage() {
        for (JsonNode scenario : scenarios) {
            JsonNode expected = scenario.get("expected");
            assertValidMove(text(scenario, "id"), expected);
            if (expected.has("alternatives")) {
                expected.get("alternatives").forEach(alternative -> assertValidMove(text(scenario, "id"), alternative));
            }
        }
    }

    @Test
    void atLeastTwelveScenariosDescribeTheFullChain() {
        assertThat(scenariosWithChain()).hasSizeGreaterThanOrEqualTo(MIN_FULL_CHAINS);
    }

    @Test
    void everyChainStartsWithTheExpectedMoveAndEndsWithTheOnlyFinalAnswer() {
        for (JsonNode scenario : scenariosWithChain()) {
            String id = text(scenario, "id");
            List<JsonNode> chain = new ArrayList<>(scenario.get("chain").values());
            JsonNode expected = scenario.get("expected");
            JsonNode first = chain.get(0);

            if (expected.has("tool")) {
                assertThat(text(first, "tool")).as(id).isEqualTo(text(expected, "tool"));
            } else {
                assertThat(text(first.get("final"), "kind")).as(id).isEqualTo(text(expected, "final"));
            }
            assertThat(chain.get(chain.size() - 1).has("final")).as(id).isTrue();
            assertThat(chain.subList(0, chain.size() - 1)).as(id).allSatisfy(step -> {
                assertThat(step.has("final")).isFalse();
                assertValidMove(id, step);
            });
        }
    }

    @Test
    void everyFinalAnswerOfAChainIsWellFormed() {
        for (JsonNode scenario : scenariosWithChain()) {
            String id = text(scenario, "id");
            List<JsonNode> chain = new ArrayList<>(scenario.get("chain").values());
            JsonNode last = chain.get(chain.size() - 1);
            JsonNode answer = last.get("final");
            int toolSteps = chain.size() - 1;

            assertThat(FinalKind.valueOf(text(answer, "kind"))).as(id).isNotNull();
            assertThat(text(answer, "text")).as(id).isNotBlank();
            if (answer.has("facts")) {
                answer.get("facts").forEach(fact -> {
                    assertThat(text(fact, "text")).as(id).isNotBlank();
                    assertThat(fact.get("step").asInt()).as(id + ": fact refers to a tool step").isBetween(0, toolSteps - 1);
                });
            }
            for (String listSource : List.of("assumptionsFrom", "gapsFrom")) {
                if (answer.has(listSource)) {
                    Matcher path = STEP_PATH.matcher(text(answer, listSource));
                    assertThat(path.matches()).as(id + ": " + listSource).isTrue();
                    assertThat(Integer.parseInt(path.group(1))).as(id).isLessThan(toolSteps);
                }
            }
            if (last.has("actions")) {
                last.get("actions").forEach(action -> assertThat(UiActionType.valueOf(action.asString())).isNotNull());
            }
        }
    }

    @Test
    void chainStepsReferOnlyToResultsOfEarlierToolSteps() {
        for (JsonNode scenario : scenariosWithChain()) {
            List<JsonNode> chain = new ArrayList<>(scenario.get("chain").values());
            for (int index = 0; index < chain.size(); index++) {
                for (String placeholder : placeholders(chain.get(index))) {
                    Matcher reference = STEP_REFERENCE.matcher(placeholder);
                    assertThat(reference.matches())
                            .as("%s, step %d: ${%s}", text(scenario, "id"), index, placeholder)
                            .isTrue();
                    assertThat(Integer.parseInt(reference.group(1)))
                            .as("%s, step %d refers to an earlier step", text(scenario, "id"), index)
                            .isLessThan(index);
                }
            }
        }
    }

    @Test
    void expectedArgumentsUseOnlyKnownDatePlaceholders() {
        for (JsonNode scenario : scenarios) {
            assertThat(placeholders(scenario.get("expected")))
                    .as(text(scenario, "id"))
                    .allMatch(placeholder -> DATE_PLACEHOLDER.matcher(placeholder).matches());
        }
    }

    @Test
    void conditionsReferToExistingScenariosAndBankOperations() {
        Set<String> ids = scenarios.stream().map(scenario -> text(scenario, "id")).collect(Collectors.toSet());
        for (JsonNode scenario : scenarios) {
            JsonNode when = scenario.get("when");
            if (when == null) {
                continue;
            }
            if (when.has("after")) {
                assertThat(ids).as(text(scenario, "id")).contains(text(when, "after"));
                assertThat(scenario.has("history")).as(text(scenario, "id") + " needs history").isTrue();
            }
            if (when.has("bankFault")) {
                assertThat(BankOperation.valueOf(text(when.get("bankFault"), "operation"))).isNotNull();
                assertThat(when.get("bankFault").get("status").asInt()).isBetween(400, 599);
            }
        }
    }

    @Test
    void historyMessagesHaveAKnownRoleAndText() {
        for (JsonNode scenario : scenarios) {
            if (scenario.has("history")) {
                assertThat(scenario.get("history").values()).as(text(scenario, "id")).isNotEmpty().allSatisfy(message -> {
                    assertThat(ConversationRole.valueOf(text(message, "role"))).isNotNull();
                    assertThat(text(message, "text")).isNotBlank();
                });
            }
        }
    }

    /** The stub model picks a scenario by the utterance and these two conditions. */
    @Test
    void utteranceWithItsConditionsIdentifiesAScenario() {
        Set<String> keys = new HashSet<>();
        for (JsonNode scenario : scenarios) {
            JsonNode when = scenario.get("when");
            boolean pending = when != null && when.has("pendingPayment") && when.get("pendingPayment").asBoolean();
            String after = when != null && when.has("after") ? text(when, "after") : "";
            String key = text(scenario, "utterance").toLowerCase() + "|" + pending + "|" + after;
            assertThat(keys.add(key)).as("duplicate scenario key " + key).isTrue();
        }
    }

    @Test
    void yesAndNoWithAPendingPaymentOpenTheOtpDialogAndCancel() {
        assertThat(expectedTool(pendingScenario("Да"))).isEqualTo("request_otp_dialog");
        assertThat(expectedTool(pendingScenario("Нет"))).isEqualTo("cancel_payment");
    }

    @Test
    void noScenarioEverExpectsASignature() {
        assertThat(scenarios).allSatisfy(scenario -> assertThat(scenario.toString())
                .doesNotContain("sign_payment")
                .doesNotContain("confirm_payment"));
    }

    @Test
    void preparedPaymentAnswersUseTheRequiredWordingAndShowTheConfirmationCard() {
        List<JsonNode> prepared = scenariosWithChain().stream()
                .filter(scenario -> {
                    List<JsonNode> chain = new ArrayList<>(scenario.get("chain").values());
                    boolean prepares = chain.stream()
                            .anyMatch(step -> step.has("tool") && text(step, "tool").equals("prepare_payment"));
                    return prepares && text(chain.get(chain.size() - 1).get("final"), "kind").equals("ANSWER");
                })
                .toList();

        assertThat(prepared).hasSizeGreaterThanOrEqualTo(3).allSatisfy(scenario -> {
            List<JsonNode> chain = new ArrayList<>(scenario.get("chain").values());
            JsonNode last = chain.get(chain.size() - 1);
            assertThat(text(last.get("final"), "text"))
                    .startsWith("Черновик платежа подготовлен. Подтвердите отправку.");
            assertThat(last.get("actions").values()).extracting(JsonNode::asString)
                    .containsExactly("SHOW_PAYMENT_CONFIRMATION");
        });
    }

    @Test
    void whyQuestionsStartWithTheReasoningTrace() {
        List<JsonNode> why = scenarios.stream().filter(scenario -> text(scenario, "kind").equals("why")).toList();

        assertThat(why).hasSizeGreaterThanOrEqualTo(3)
                .allSatisfy(scenario -> assertThat(expectedTool(scenario)).isEqualTo("get_reasoning_trace"));
    }

    private static void assertValidMove(String scenarioId, JsonNode move) {
        boolean callsTool = move.has("tool");
        assertThat(callsTool ^ move.has("final")).as(scenarioId + ": either tool or final").isTrue();
        if (!callsTool) {
            assertThat(FinalKind.valueOf(text(move, "final"))).isNotNull();
            return;
        }
        AgentTool tool = AgentTool.byToolName(text(move, "tool")).orElseThrow(
                () -> new AssertionError(scenarioId + ": unknown tool " + text(move, "tool")));
        assertThat(move.has("arguments")).as(scenarioId + ": arguments of " + tool.toolName()).isTrue();
        assertThat(Components.jsonNames(tool.parametersType()))
                .as(scenarioId + ": arguments of " + tool.toolName())
                .containsAll(move.get("arguments").propertyNames());
    }

    private static List<JsonNode> scenariosWithChain() {
        return scenarios.stream().filter(scenario -> scenario.has("chain")).toList();
    }

    private static JsonNode pendingScenario(String utterance) {
        return scenarios.stream()
                .filter(scenario -> text(scenario, "utterance").equals(utterance))
                .filter(scenario -> scenario.has("when") && scenario.get("when").has("pendingPayment"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No scenario for '" + utterance + "' with a pending payment"));
    }

    private static String expectedTool(JsonNode scenario) {
        return text(scenario.get("expected"), "tool");
    }

    private static List<String> placeholders(JsonNode node) {
        Matcher matcher = PLACEHOLDER.matcher(node.toString());
        List<String> found = new ArrayList<>();
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        assertThat(value).as("field '%s' of %s", field, node).isNotNull();
        return value.asString();
    }
}
