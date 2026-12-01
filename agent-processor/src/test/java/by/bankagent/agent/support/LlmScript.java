package by.bankagent.agent.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.LlmFact;
import by.bankagent.contracts.llm.LlmServiceApi;
import by.bankagent.contracts.llm.LlmUsage;
import by.bankagent.contracts.llm.ToolCall;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/**
 * A fake {@code llm-service} that plays a prepared sequence of model steps: the n-th request of the
 * script gets the n-th answer, whatever it contains.
 */
public final class LlmScript {

    public static final LlmUsage USAGE = new LlmUsage("stub", "stub-model", "agent_system_v1", 100, 20, 150);

    private final WireMockServer server;
    private final JsonMapper json;
    private final String scenario = "llm-script-" + UUID.randomUUID();
    private int answers;

    public LlmScript(WireMockServer server, JsonMapper json) {
        this.server = server;
        this.json = json;
    }

    public static ToolCall call(String id, String tool, Map<String, Object> arguments) {
        return new ToolCall(id, tool, arguments);
    }

    public static FinalAnswer answer(String text, LlmFact... facts) {
        return new FinalAnswer(FinalKind.ANSWER, text, List.of(facts), List.of(), List.of(), List.of(), null);
    }

    public static FinalAnswer clarification(String text, String reason, String... missing) {
        return new FinalAnswer(FinalKind.CLARIFICATION, text, List.of(), List.of(), List.of(), List.of(missing), reason);
    }

    public LlmScript thenCalls(ToolCall... calls) {
        return then(okJson(json.writeValueAsString(new AgentStepResponse(List.of(calls), null, USAGE, "raw"))));
    }

    /** The model asks for the calls, but its answer arrives only after the delay. */
    public LlmScript thenCallsAfter(Duration delay, ToolCall... calls) {
        return then(okJson(json.writeValueAsString(new AgentStepResponse(List.of(calls), null, USAGE, "raw")))
                .withFixedDelay((int) delay.toMillis()));
    }

    public LlmScript thenAnswers(FinalAnswer answer) {
        return then(okJson(json.writeValueAsString(new AgentStepResponse(List.of(), answer, USAGE, "raw"))));
    }

    public LlmScript thenFails(int status, String code, String detail, boolean retryable) {
        return then(Fakes.problem(status, code, detail, retryable, Map.of()));
    }

    public LlmScript thenDropsConnection() {
        return then(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
    }

    /** The requests the agent sent, in order. */
    public List<AgentStepRequest> requests() {
        return server.findAll(postRequestedFor(urlEqualTo(LlmServiceApi.AGENT_STEP))).stream()
                .map(request -> json.readValue(request.getBodyAsString(), AgentStepRequest.class))
                .toList();
    }

    private LlmScript then(ResponseDefinitionBuilder response) {
        server.stubFor(post(urlEqualTo(LlmServiceApi.AGENT_STEP))
                .inScenario(scenario)
                .whenScenarioStateIs(state(answers))
                .willSetStateTo(state(answers + 1))
                .willReturn(response));
        answers++;
        return this;
    }

    private static String state(int index) {
        return index == 0 ? Scenario.STARTED : "answered-" + index;
    }
}
