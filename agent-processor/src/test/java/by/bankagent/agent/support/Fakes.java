package by.bankagent.agent.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentList;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.retrieval.GlossaryMatch;
import by.bankagent.contracts.retrieval.NormalizeTextResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Fake neighbours by contract: retrieval, payment and forecast processors and the bank adapter on one server. */
public final class Fakes {

    public static final String NORMALIZE = "/internal/v1/text/normalize";
    public static final String PROFILE = "/internal/v1/clients/" + TestData.CLIENT_ID;
    public static final String BALANCES = PROFILE + "/balances";
    public static final String RESOLVE = PROFILE + "/counterparties/resolve";
    public static final String SEARCH = PROFILE + "/payments/search";
    public static final String SUMMARY = PROFILE + "/payments/summary";
    public static final String INTENTS = PROFILE + "/payment-intents";
    public static final String FORECASTS = PROFILE + "/forecasts";

    private final WireMockServer server;
    private final JsonMapper json;

    public Fakes(WireMockServer server, JsonMapper json) {
        this.server = server;
        this.json = json;
    }

    public static String cancelPath(String intentId) {
        return "/internal/v1/payment-intents/" + intentId + "/cancel";
    }

    public void glossaryFinds(GlossaryMatch... terms) {
        answers(post(urlPathEqualTo(NORMALIZE)), new NormalizeTextResponse("text", "text", List.of(terms)));
    }

    public void profileIsKnown() {
        answers(get(urlPathEqualTo(PROFILE)), TestData.profile());
    }

    public void pendingIntents(String chatId, PaymentIntent... intents) {
        answers(get(urlPathEqualTo(INTENTS)).withQueryParam("chatId", equalTo(chatId)),
                new PaymentIntentList(List.of(intents)));
    }

    /** Intents of the chat in one status; stubbed after {@link #pendingIntents}, it wins for that status. */
    public void intentsInStatus(String chatId, PaymentIntentStatus status, PaymentIntent... intents) {
        answers(get(urlPathEqualTo(INTENTS))
                        .withQueryParam("chatId", equalTo(chatId))
                        .withQueryParam("status", equalTo(status.name())),
                new PaymentIntentList(List.of(intents)));
    }

    public void answers(MappingBuilder request, Object body) {
        server.stubFor(request.willReturn(okJson(json.writeValueAsString(body))));
    }

    public void fails(MappingBuilder request, int status, String code, String detail, boolean retryable, Map<String, Object> extra) {
        server.stubFor(request.willReturn(problem(status, code, detail, retryable, extra)));
    }

    /** A ProblemDetail of our contract, as every service of the system answers on an error. */
    public static ResponseDefinitionBuilder problem(
            int status, String code, String detail, boolean retryable, Map<String, Object> extra) {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "about:blank");
        problem.put("status", status);
        problem.put("detail", detail);
        problem.put("code", code);
        problem.put("retryable", retryable);
        problem.putAll(extra);
        return aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/problem+json")
                .withBody(JsonMapper.builder().build().writeValueAsString(problem));
    }
}
