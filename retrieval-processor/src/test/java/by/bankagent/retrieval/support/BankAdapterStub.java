package by.bankagent.retrieval.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import java.util.List;

import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.CounterpartyList;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentList;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import com.github.tomakehurst.wiremock.WireMockServer;
import tools.jackson.databind.json.JsonMapper;

/** A stand-in for {@code bank-adapter}: answers with contract DTOs serialized the way the adapter does. */
public final class BankAdapterStub {

    private static final String BANK = "ОАО 'СБЕР БАНК' Г.МИНСК";
    private static final String BIC = "BPSBBY2X";

    private final WireMockServer server = new WireMockServer(options().dynamicPort());
    private final JsonMapper json = JsonMapper.builder().build();

    public BankAdapterStub() {
        server.start();
    }

    public String baseUrl() {
        return server.baseUrl();
    }

    public void reset() {
        server.resetAll();
    }

    public static Counterparty counterparty(String counterpartyId, String name, String unp, String account) {
        return new Counterparty(counterpartyId, name, unp, account, BANK, BIC);
    }

    public static Payment payment(long documentId, PaymentStatus status, String name, String unp, String account) {
        return new Payment(
                documentId, status, null, null, null, null, null, null, null, null, name, unp, account,
                BANK, BIC, null, null, null, null, null, null, null, false, 30700047L);
    }

    public void hasDirectory(long clientId, Counterparty... counterparties) {
        server.stubFor(get(urlPathEqualTo(counterpartiesPath(clientId)))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody(json.writeValueAsString(new CounterpartyList(List.of(counterparties))))));
    }

    public void hasPayments(long clientId, Payment... payments) {
        server.stubFor(get(urlPathEqualTo(paymentsPath(clientId)))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody(json.writeValueAsString(new PaymentList(List.of(payments))))));
    }

    /** Both reads of the client answer with a ProblemDetail of the given code. */
    public void failsWith(long clientId, int status, String code, boolean retryable) {
        String problem = """
                {"type":"about:blank","title":"Error","status":%d,"detail":"Текст ошибки от bank-adapter",
                 "code":"%s","retryable":%s}
                """.formatted(status, code, retryable);
        for (String path : List.of(counterpartiesPath(clientId), paymentsPath(clientId))) {
            server.stubFor(get(urlPathEqualTo(path))
                    .willReturn(aResponse()
                            .withStatus(status)
                            .withHeader("Content-Type", "application/problem+json")
                            .withBody(problem)));
        }
    }

    public int directoryReads(long clientId) {
        return server.findAll(getRequestedFor(urlPathEqualTo(counterpartiesPath(clientId)))).size();
    }

    public void verifyPaymentsReadSince(long clientId, String dateFrom) {
        server.verify(getRequestedFor(urlPathEqualTo(paymentsPath(clientId)))
                .withQueryParam("dateFrom", equalTo(dateFrom)));
    }

    private static String counterpartiesPath(long clientId) {
        return "/internal/v1/clients/" + clientId + "/counterparties";
    }

    private static String paymentsPath(long clientId) {
        return "/internal/v1/clients/" + clientId + "/payments";
    }
}
