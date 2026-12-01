package by.bankagent.agent.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.agent.support.Fakes;
import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.EvalModelResult;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.contracts.agent.EvalRunStatus;
import by.bankagent.contracts.agent.EvalScenarioResult;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.LlmServiceApi;
import by.bankagent.contracts.llm.LlmUsage;
import by.bankagent.contracts.llm.ModelProfile;
import by.bankagent.contracts.llm.ModelProfileList;
import by.bankagent.contracts.llm.ToolCall;
import by.bankagent.contracts.llm.ToolMode;
import com.github.tomakehurst.wiremock.client.WireMock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.MediaType;

/**
 * A comparison run against a fake {@code llm-service}: three reference scenarios get a model answer,
 * every other first step fails, so each metric has a value that can be computed by hand.
 */
class EvalRunTest extends IntegrationTest {

    private static final int REFERENCE_SCENARIOS = 59;
    private static final String PROFILE = "default";
    private static final int PROMPT_TOKENS = 100;
    private static final int COMPLETION_TOKENS = 20;

    @Autowired
    private EvalService evals;

    @BeforeEach
    void modelsAreConfigured() {
        fakes.answers(WireMock.get(WireMock.urlEqualTo(LlmServiceApi.MODELS)), new ModelProfileList(List.of(new ModelProfile(
                PROFILE, "deepseek-flash", ToolMode.NATIVE, Money.parse("0.50"), Money.parse("1.50"), "USD")), PROFILE));
    }

    @Test
    void runIsAcceptedAtOnceAndStoresMetricsWithPerScenarioBreakdown() throws Exception {
        modelAnswers("Отправь 700 рублей", null, new FinalAnswer(FinalKind.CLARIFICATION, "Кому?", List.of(),
                List.of(), List.of(), List.of("получатель"), "Без получателя платёж не подготовить"), 150);
        // Today is 2026-12-01 in the bank's zone; the scenario expects dateFrom = today - 30 days.
        modelAnswers("Что я платил Алфе за последние 30 дней?",
                new ToolCall("c1", "find_payments", Map.of("counterparty", "Алфа", "dateFrom", "2026-11-24")), null, 400);
        modelAnswers("Что по остаткам на р/с?",
                new ToolCall("c1", "find_payments", Map.of("counterparty", "Альфа")), null, 300);
        NEIGHBOURS.stubFor(WireMock.post(WireMock.urlEqualTo(LlmServiceApi.AGENT_STEP)).atPriority(9)
                .willReturn(Fakes.problem(503, "LLM_UNAVAILABLE", "Модель недоступна", true, Map.of())));

        EvalRun accepted = startRun(PROFILE);

        assertThat(accepted.status()).isIn(EvalRunStatus.QUEUED, EvalRunStatus.RUNNING);
        assertThat(accepted.profiles()).containsExactly(PROFILE);
        assertThat(accepted.scenarioCount()).isEqualTo(REFERENCE_SCENARIOS);

        EvalRun finished = awaitFinished(accepted.runId());

        assertThat(finished.status()).isEqualTo(EvalRunStatus.COMPLETED);
        assertThat(finished.finishedAt()).isNotNull();
        EvalModelResult result = finished.results().getFirst();
        assertThat(result.scenarioCount()).isEqualTo(REFERENCE_SCENARIOS);
        // Shares are stored with four decimal places: 2/59 and 1/59.
        assertThat(result.toolAccuracy()).isEqualTo(0.0339);
        assertThat(result.argumentAccuracy()).isEqualTo(0.0169);
        assertThat(result.failures()).isEqualTo(REFERENCE_SCENARIOS - 3);
        assertThat(result.latencyP50Ms()).isEqualTo(300);
        assertThat(result.latencyP95Ms()).isEqualTo(400);
        assertThat(result.promptTokens()).isEqualTo(3L * PROMPT_TOKENS);
        assertThat(result.completionTokens()).isEqualTo(3L * COMPLETION_TOKENS);
        // 300 * 0.50 / 1e6 + 60 * 1.50 / 1e6
        assertThat(result.cost()).isEqualTo(Money.parse("0.00024"));
        assertThat(result.costCurrency()).isEqualTo("USD");

        assertThat(scenario(result, "Отправь 700 рублей"))
                .extracting(EvalScenarioResult::actualFinalKind, EvalScenarioResult::toolMatched,
                        EvalScenarioResult::argumentsMatched, EvalScenarioResult::errorCode)
                .containsExactly(FinalKind.CLARIFICATION, true, true, null);
        assertThat(scenario(result, "Что я платил Алфе за последние 30 дней?"))
                .extracting(EvalScenarioResult::actualTool, EvalScenarioResult::toolMatched,
                        EvalScenarioResult::argumentsMatched)
                .containsExactly("find_payments", true, false);
        assertThat(scenario(result, "Что по остаткам на р/с?"))
                .extracting(EvalScenarioResult::expectedTool, EvalScenarioResult::actualTool,
                        EvalScenarioResult::toolMatched)
                .containsExactly("get_balances", "find_payments", false);
        assertThat(result.scenarios()).filteredOn(item -> item.errorCode() != null)
                .allSatisfy(item -> assertThat(item.errorCode()).isEqualTo("LLM_UNAVAILABLE"));
    }

    @Test
    void stepsOfARunExecuteNoTools() throws Exception {
        modelAnswers("Что по остаткам на р/с?", new ToolCall("c1", "get_balances", Map.of()), null, 100);
        NEIGHBOURS.stubFor(WireMock.post(WireMock.urlEqualTo(LlmServiceApi.AGENT_STEP)).atPriority(9)
                .willReturn(Fakes.problem(503, "LLM_UNAVAILABLE", "Модель недоступна", true, Map.of())));

        awaitFinished(startRun(PROFILE).runId());

        assertThat(NEIGHBOURS.findAll(WireMock.getRequestedFor(WireMock.urlPathEqualTo(Fakes.BALANCES)))).isEmpty();
    }

    @Test
    void runOnUnknownProfileFailsWithAReadableReason() throws Exception {
        EvalRun finished = awaitFinished(startRun("no-such-profile").runId());

        assertThat(finished.status()).isEqualTo(EvalRunStatus.FAILED);
        assertThat(finished.results()).isEmpty();
        assertThat(finished.failureReason()).isEqualTo(
                "Профили моделей не найдены: no-such-profile. Проверьте список доступных профилей.");
    }

    @Test
    void runOutlivesTheRequestThatStartedItAndKeepsItsLanguage() {
        AtomicBoolean requestFinished = new AtomicBoolean();
        // Like the servlet container: the request's locale is resolved lazily and fails once the request is recycled.
        LocaleContextHolder.setLocaleContext(() -> {
            if (requestFinished.get()) {
                throw new IllegalStateException("The request object has been recycled");
            }
            return Locale.ENGLISH;
        });
        String runId;
        try {
            runId = evals.start(new EvalRunRequest(List.of("no-such-profile"))).runId();
        } finally {
            requestFinished.set(true);
            LocaleContextHolder.resetLocaleContext();
        }

        EvalRun finished = awaitFinished(runId);

        assertThat(finished.status()).isEqualTo(EvalRunStatus.FAILED);
        assertThat(finished.failureReason()).startsWith("Model profiles not found: no-such-profile.");
    }

    @Test
    void listShowsTheNewestRunFirstWithoutBreakdown() throws Exception {
        NEIGHBOURS.stubFor(WireMock.post(WireMock.urlEqualTo(LlmServiceApi.AGENT_STEP))
                .willReturn(Fakes.problem(503, "LLM_UNAVAILABLE", "Модель недоступна", true, Map.of())));
        clock.advance(Duration.ofDays(1));
        String runId = awaitFinished(startRun(PROFILE).runId()).runId();

        mockMvc.perform(get(AgentProcessorApi.EVALS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].runId").value(runId))
                .andExpect(jsonPath("$.items[0].results[0].failures").value(REFERENCE_SCENARIOS))
                .andExpect(jsonPath("$.items[0].results[0].scenarios").isEmpty());
    }

    @Test
    void requestWithoutProfilesIsRejected() throws Exception {
        mockMvc.perform(post(AgentProcessorApi.EVALS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"profiles\":[]}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void unknownRunIsNotFound() throws Exception {
        mockMvc.perform(get(AgentProcessorApi.EVAL, "missing-run"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVAL_RUN_NOT_FOUND"));
    }

    private void modelAnswers(String utterance, ToolCall call, FinalAnswer answer, long latencyMs) {
        LlmUsage usage = new LlmUsage(PROFILE, "deepseek-flash", "agent_system_v1", PROMPT_TOKENS, COMPLETION_TOKENS, latencyMs);
        AgentStepResponse response = new AgentStepResponse(call == null ? List.of() : List.of(call), answer, usage, "raw");
        NEIGHBOURS.stubFor(WireMock.post(WireMock.urlEqualTo(LlmServiceApi.AGENT_STEP)).atPriority(1)
                .withRequestBody(WireMock.containing(utterance))
                .willReturn(WireMock.okJson(json.writeValueAsString(response))));
    }

    private EvalRun startRun(String profile) throws Exception {
        String body = mockMvc.perform(post(AgentProcessorApi.EVALS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new EvalRunRequest(List.of(profile)))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return json.readValue(body, EvalRun.class);
    }

    private EvalRun awaitFinished(String runId) {
        return await().atMost(Duration.ofSeconds(30)).until(() -> readRun(runId),
                run -> run.status() == EvalRunStatus.COMPLETED || run.status() == EvalRunStatus.FAILED);
    }

    private EvalRun readRun(String runId) throws Exception {
        String body = mockMvc.perform(get(AgentProcessorApi.EVAL, runId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return json.readValue(body, EvalRun.class);
    }

    private static EvalScenarioResult scenario(EvalModelResult result, String utterance) {
        return result.scenarios().stream().filter(item -> item.utterance().equals(utterance)).findFirst().orElseThrow();
    }
}
