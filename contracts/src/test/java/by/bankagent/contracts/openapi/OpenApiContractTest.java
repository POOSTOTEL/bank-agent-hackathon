package by.bankagent.contracts.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.EvalModelResult;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunList;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.contracts.agent.EvalRunStatus;
import by.bankagent.contracts.agent.EvalScenarioResult;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.ClientType;
import by.bankagent.contracts.bankadapter.CurrencyTotal;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.bankadapter.UnavailableAccount;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.SourceType;
import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.EmbeddingsRequest;
import by.bankagent.contracts.llm.EmbeddingsResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.GlossaryHint;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.contracts.llm.LlmFact;
import by.bankagent.contracts.llm.LlmMessage;
import by.bankagent.contracts.llm.LlmRole;
import by.bankagent.contracts.llm.LlmUsage;
import by.bankagent.contracts.llm.ModelProfile;
import by.bankagent.contracts.llm.ModelProfileList;
import by.bankagent.contracts.llm.PendingPaymentContext;
import by.bankagent.contracts.llm.RerankRequest;
import by.bankagent.contracts.llm.RerankResponse;
import by.bankagent.contracts.llm.RerankResult;
import by.bankagent.contracts.llm.StepContext;
import by.bankagent.contracts.llm.ToolCall;
import by.bankagent.contracts.llm.ToolDefinition;
import by.bankagent.contracts.llm.ToolMode;
import by.bankagent.contracts.llm.TranscriptionResponse;
import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.contracts.support.Components;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** Keeps the OpenAPI files and the record DTOs from drifting apart: same schema names, same property names. */
class OpenApiContractTest {

    private static final Pattern LOCAL_REFERENCE = Pattern.compile("\"\\$ref\":\"#/components/([a-zA-Z]+)/([A-Za-z]+)\"");

    private static final List<Class<? extends Record>> LLM_RECORDS = List.of(
            AgentStepRequest.class, AgentStepResponse.class, LlmMessage.class, ToolCall.class, ToolDefinition.class,
            StepContext.class, GlossaryHint.class, PendingPaymentContext.class, FinalAnswer.class, LlmFact.class,
            LlmUsage.class, EmbeddingsRequest.class, EmbeddingsResponse.class, RerankRequest.class,
            RerankResponse.class, RerankResult.class, TranscriptionResponse.class, ModelProfile.class,
            ModelProfileList.class, Assumption.class, DataGap.class);

    private static final List<Class<? extends Enum<?>>> LLM_ENUMS =
            List.of(LlmRole.class, FinalKind.class, ToolMode.class);

    private static final List<Class<? extends Record>> FACADE_RECORDS = List.of(
            FieldViolation.class, SourceRef.class, AnswerFact.class, Assumption.class, DataGap.class, ToolError.class,
            TurnStep.class, UiAction.class, PaymentRecipient.class, PaymentRequisites.class, RequisiteSource.class,
            PaymentWarning.class, PaymentIntent.class, ConfirmPaymentRequest.class, AccountBalance.class,
            UnavailableAccount.class, CurrencyTotal.class, Payment.class, PaymentEventPayload.class, AuditEvent.class,
            AuditEventPage.class, ModelProfile.class, ModelProfileList.class, EvalRunRequest.class,
            EvalScenarioResult.class, EvalModelResult.class, EvalRun.class, EvalRunList.class);

    private static final List<Class<? extends Enum<?>>> FACADE_ENUMS = List.of(
            ClientType.class, ConversationRole.class, MessageChannel.class, TurnStatus.class, SourceType.class,
            StepType.class, StepStatus.class, UiActionType.class, PaymentStatus.class, RequisiteField.class,
            PaymentIntentStatus.class, PaymentIntentCloseReason.class, AuditEventType.class, ToolMode.class,
            EvalRunStatus.class, FinalKind.class);

    private static final List<Class<? extends Record>> ADMIN_RECORDS = List.of(
            FieldViolation.class, SourceRef.class, ToolError.class, TurnStep.class, AuditEvent.class,
            AuditEventPage.class, ModelProfile.class, ModelProfileList.class, EvalRunRequest.class,
            EvalScenarioResult.class, EvalModelResult.class, EvalRun.class, EvalRunList.class);

    private static final List<Class<? extends Enum<?>>> ADMIN_ENUMS = List.of(
            SourceType.class, StepType.class, StepStatus.class, AuditEventType.class, ToolMode.class,
            EvalRunStatus.class, FinalKind.class);

    private static JsonNode llmService;
    private static JsonNode facade;
    private static JsonNode admin;

    @BeforeAll
    static void loadSpecifications() throws IOException {
        llmService = load("/openapi/llm-service.yaml");
        facade = load("/openapi/facade.yaml");
        admin = load("/openapi/admin.yaml");
    }

    @Test
    void llmServiceSchemasHaveThePropertiesOfTheContractRecords() {
        assertThat(LLM_RECORDS).allSatisfy(type -> assertSchemaMatchesRecord(llmService, type));
    }

    @Test
    void llmServiceEnumsHaveTheValuesOfTheContractEnums() {
        assertThat(LLM_ENUMS).allSatisfy(type -> assertSchemaMatchesEnum(llmService, type));
    }

    @Test
    void llmServiceDescribesNoSchemaWithoutAContractType() {
        Set<String> expected = new TreeSet<>(List.of("Money", "Problem", "Health"));
        LLM_RECORDS.forEach(type -> expected.add(type.getSimpleName()));
        LLM_ENUMS.forEach(type -> expected.add(type.getSimpleName()));

        assertThat(new TreeSet<>(schemas(llmService).propertyNames())).isEqualTo(expected);
    }

    @Test
    void llmServiceProblemListsEveryLlmErrorCode() {
        List<String> codes = strings(schemas(llmService).get("Problem").get("properties").get("code").get("enum"));

        assertThat(codes).containsAll(Arrays.stream(LlmErrorCode.values()).map(LlmErrorCode::code).toList());
    }

    @Test
    void llmServiceExposesThePathsOfTheArchitecture() {
        assertThat(operations(llmService)).containsExactlyInAnyOrder(
                "POST /v1/agent/step",
                "POST /v1/embeddings",
                "POST /v1/rerank",
                "POST /v1/transcriptions",
                "GET /v1/models",
                "GET /health");
    }

    @Test
    void facadeSchemasHaveThePropertiesOfTheContractRecords() {
        assertThat(FACADE_RECORDS).allSatisfy(type -> assertSchemaMatchesRecord(facade, type));
    }

    @Test
    void facadeEnumsHaveTheValuesOfTheContractEnums() {
        assertThat(FACADE_ENUMS).allSatisfy(type -> assertSchemaMatchesEnum(facade, type));
    }

    /** The external API of the architecture, section 6.1. */
    @Test
    void facadeExposesThePathsOfTheArchitecture() {
        assertThat(operations(facade)).containsExactlyInAnyOrder(
                "GET /demo/clients",
                "POST /sessions",
                "DELETE /sessions/current",
                "GET /chats",
                "POST /chats",
                "GET /chats/{chatId}/messages",
                "POST /chats/{chatId}/messages",
                "POST /chats/{chatId}/voice",
                "GET /payment-intents/{intentId}",
                "POST /payment-intents/{intentId}/confirm",
                "POST /payment-intents/{intentId}/cancel",
                "GET /overview",
                "GET /audit/events",
                "GET /models",
                "GET /evals",
                "POST /evals",
                "GET /evals/{runId}");
    }

    @Test
    void adminSchemasHaveThePropertiesOfTheContractRecords() {
        assertThat(ADMIN_RECORDS).allSatisfy(type -> assertSchemaMatchesRecord(admin, type));
    }

    @Test
    void adminEnumsHaveTheValuesOfTheContractEnums() {
        assertThat(ADMIN_ENUMS).allSatisfy(type -> assertSchemaMatchesEnum(admin, type));
    }

    @Test
    void adminContractListsEveryAdminEndpoint() {
        assertThat(operations(admin)).containsExactlyInAnyOrder(
                "GET /services/health",
                "GET /audit/events",
                "GET /turns/{turnId}/trace",
                "GET /models",
                "GET /evals",
                "POST /evals",
                "GET /evals/{runId}");
    }

    @Test
    void adminTurnTraceAllowsNoChatAndClientBeforeAuditArrives() {
        JsonNode trace = schemas(admin).get("TurnTrace");

        assertThat(strings(trace.get("required"))).doesNotContain("chatId", "clientId");
        assertThat(strings(trace.get("properties").get("chatId").get("type"))).contains("null");
        assertThat(strings(trace.get("properties").get("clientId").get("type"))).contains("null");
        assertThat(strings(trace.get("required"))).contains("auditPending");
    }

    @Test
    void facadeAgentMessageSeparatesFactsAssumptionsAndGaps() {
        JsonNode message = schemas(facade).get("ChatMessage");

        assertThat(strings(message.get("required")))
                .contains("text", "facts", "assumptions", "gaps", "steps", "actions", "status");
        assertThat(message.get("properties").get("facts").get("items").get("$ref").asString())
                .isEqualTo("#/components/schemas/AnswerFact");
        assertThat(strings(schemas(facade).get("AnswerFact").get("required"))).contains("stepId", "sources");
    }

    @Test
    void everyLocalReferenceResolves() {
        assertThat(List.of(llmService, facade, admin)).allSatisfy(specification -> {
            Matcher reference = LOCAL_REFERENCE.matcher(specification.toString());
            while (reference.find()) {
                assertThat(specification.get("components").get(reference.group(1)).has(reference.group(2)))
                        .as(reference.group())
                        .isTrue();
            }
        });
    }

    @Test
    void moneyIsADecimalStringInBothSpecifications() {
        assertThat(List.of(llmService, facade, admin)).allSatisfy(specification -> {
            JsonNode money = schemas(specification).get("Money");
            assertThat(money.get("type").asString()).isEqualTo("string");
            assertThat(money.get("pattern").asString()).isEqualTo("^" + Money.PATTERN + "$");
        });
    }

    private static void assertSchemaMatchesRecord(JsonNode specification, Class<? extends Record> type) {
        JsonNode schema = schemas(specification).get(type.getSimpleName());
        assertThat(schema).as("schema " + type.getSimpleName()).isNotNull();
        assertThat(new ArrayList<>(schema.get("properties").propertyNames()))
                .as("properties of " + type.getSimpleName())
                .containsExactlyInAnyOrderElementsOf(Components.jsonNames(type));
    }

    private static void assertSchemaMatchesEnum(JsonNode specification, Class<? extends Enum<?>> type) {
        JsonNode schema = schemas(specification).get(type.getSimpleName());
        assertThat(schema).as("schema " + type.getSimpleName()).isNotNull();
        assertThat(strings(schema.get("enum")))
                .as("values of " + type.getSimpleName())
                .containsExactlyElementsOf(Arrays.stream(type.getEnumConstants()).map(Enum::name).toList());
    }

    private static List<String> operations(JsonNode specification) {
        List<String> operations = new ArrayList<>();
        specification.get("paths").properties().forEach(path -> path.getValue().propertyNames().stream()
                .filter(name -> !name.equals("parameters"))
                .forEach(method -> operations.add(method.toUpperCase() + " " + path.getKey())));
        return operations;
    }

    private static JsonNode schemas(JsonNode specification) {
        return specification.get("components").get("schemas");
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asString()));
        return values;
    }

    private static JsonNode load(String resource) throws IOException {
        try (InputStream stream = OpenApiContractTest.class.getResourceAsStream(resource)) {
            assertThat(stream).as(resource + " is packaged into the contracts jar").isNotNull();
            return new YAMLMapper().readTree(stream);
        }
    }
}
