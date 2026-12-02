package by.bankagent.payment.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.ClientType;
import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.CounterpartyList;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentList;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.bankadapter.UnavailableAccount;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fake {@code bank-adapter} and {@code retrieval-processor} by their contracts: answers are the
 * serialized DTOs of {@code contracts}, errors are ProblemDetails with the contract's codes.
 */
public final class BankAdapterFake {

    private static final String CLIENTS = "/internal/v1/clients/";
    private static final String ANY_SIGNATURE = CLIENTS + "\\d+/payments/\\d+/signature";
    private static final String ANY_DRAFT = CLIENTS + "\\d+/payment-drafts";

    private final WireMockServer server;
    private final JsonMapper json;

    BankAdapterFake(WireMockServer server, JsonMapper json) {
        this.server = server;
        this.json = json;
    }

    public void hasClient(long clientId, String... accounts) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId)).willReturn(body(new ClientProfile(
                clientId, "ИП Васин", "791006979", ClientType.SOLE_PROPRIETOR, Arrays.asList(accounts)))));
    }

    public void hasBalance(long clientId, String account, String balance) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/balances")).willReturn(body(new BalancesResponse(
                clientId, List.of(new AccountBalance(account, "BYN", Money.parse(balance))), List.of(), List.of()))));
    }

    /** Balances of several accounts, each in its own currency. */
    public void hasBalances(long clientId, AccountBalance... balances) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/balances")).willReturn(body(new BalancesResponse(
                clientId, Arrays.asList(balances), List.of(), List.of()))));
    }

    /** One account with its balance and another whose balance the bank did not return. */
    public void hasBalanceAndUnavailable(
            long clientId, AccountBalance available, String unavailableAccount, CommonErrorCode reason) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/balances")).willReturn(body(new BalancesResponse(
                clientId, List.of(available),
                List.of(new UnavailableAccount(unavailableAccount, reason, "Банк не ответил вовремя.")), List.of()))));
    }

    public void hasUnavailableBalance(long clientId, String account, CommonErrorCode reason) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/balances")).willReturn(body(new BalancesResponse(
                clientId, List.of(), List.of(new UnavailableAccount(account, reason, "Банк не ответил вовремя.")),
                List.of()))));
    }

    public void hasCounterparties(long clientId, Counterparty... entries) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/counterparties"))
                .willReturn(body(new CounterpartyList(Arrays.asList(entries)))));
    }

    /** The list of documents and each of them by id. */
    public void hasPayments(long clientId, Payment... payments) {
        server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/payments"))
                .willReturn(body(new PaymentList(Arrays.asList(payments)))));
        for (Payment payment : payments) {
            server.stubFor(get(urlPathEqualTo(CLIENTS + clientId + "/payments/" + payment.documentId()))
                    .willReturn(body(payment)));
        }
    }

    public void createsDraft(long clientId, long documentId) {
        server.stubFor(post(urlPathEqualTo(CLIENTS + clientId + "/payment-drafts")).willReturn(
                body(PaymentFixture.payment(documentId).status(PaymentStatus.READY_TO_SIGN).reference(null).build())));
    }

    public void signs(long clientId, long documentId, String reference) {
        server.stubFor(signature(clientId, documentId).willReturn(accepted(documentId, reference)));
    }

    public void signsAfter(long clientId, long documentId, String reference, int delayMillis) {
        server.stubFor(signature(clientId, documentId)
                .willReturn(accepted(documentId, reference).withFixedDelay(delayMillis)));
    }

    /** Signs only when the request carries this code and answers {@code SIGNATURE_REJECTED} to any other. */
    public void signsOnlyWithOtp(long clientId, long documentId, String otp, String reference) {
        refusesSignature(clientId, documentId, CommonErrorCode.SIGNATURE_REJECTED);
        server.stubFor(signature(clientId, documentId)
                .withRequestBody(equalToJson(
                        "{\"otp\":\"" + otp + "\"}"))
                .atPriority(1)
                .willReturn(accepted(documentId, reference)));
    }

    public void refusesSignature(long clientId, long documentId, ErrorCode code) {
        server.stubFor(signature(clientId, documentId).willReturn(problem(code)));
    }

    public void failsOn(MappingBuilder request, ErrorCode code) {
        server.stubFor(request.willReturn(problem(code)));
    }

    public void resolves(long clientId, ResolveCounterpartyResponse resolution) {
        server.stubFor(post(urlPathEqualTo(CLIENTS + clientId + "/counterparties/resolve"))
                .willReturn(body(resolution)));
    }

    public static MappingBuilder paymentsOf(long clientId) {
        return get(urlPathEqualTo(CLIENTS + clientId + "/payments"));
    }

    public static MappingBuilder draftOf(long clientId) {
        return post(urlPathEqualTo(CLIENTS + clientId + "/payment-drafts"));
    }

    public List<LoggedRequest> signatureRequests() {
        return server.findAll(postRequestedFor(urlPathMatching(ANY_SIGNATURE)));
    }

    public List<LoggedRequest> draftRequests() {
        return server.findAll(postRequestedFor(urlPathMatching(ANY_DRAFT)));
    }

    public List<LoggedRequest> requests(RequestPatternBuilder pattern) {
        return server.findAll(pattern);
    }

    private static MappingBuilder signature(long clientId, long documentId) {
        return post(urlPathEqualTo(CLIENTS + clientId + "/payments/" + documentId + "/signature"));
    }

    private ResponseDefinitionBuilder accepted(long documentId, String reference) {
        return body(PaymentFixture.payment(documentId).status(PaymentStatus.ACCEPTED).reference(reference).build());
    }

    private ResponseDefinitionBuilder body(Object dto) {
        return okJson(json.writeValueAsString(dto));
    }

    private ResponseDefinitionBuilder problem(ErrorCode code) {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "about:blank");
        problem.put("status", code.httpStatus());
        problem.put("detail", "Текст ошибки " + code.code());
        problem.put("code", code.code());
        problem.put("retryable", code.retryable());
        return aResponse()
                .withStatus(code.httpStatus())
                .withHeader("Content-Type", "application/problem+json")
                .withBody(json.writeValueAsString(problem));
    }
}
