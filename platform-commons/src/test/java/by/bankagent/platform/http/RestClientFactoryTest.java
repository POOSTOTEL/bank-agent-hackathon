package by.bankagent.platform.http;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.support.TestApplication;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.service.annotation.GetExchange;

@SpringBootTest(classes = TestApplication.class)
class RestClientFactoryTest {

    private static final String REQUEST_ID = "5f0c1d2e-8a4b-4c6d-9e7f-0a1b2c3d4e5f";
    /** Wide enough for a fast stub on a machine busy with parallel builds; a 300 ms limit proved flaky there. */
    private static final int READ_TIMEOUT_MS = 2_000;
    private static final int SLOWER_THAN_READ_TIMEOUT_MS = 4_000;
    private static final String ITEM_JSON = """
            {"id": "42", "name": "ООО Альфа"}""";

    @RegisterExtension
    static final WireMockExtension REMOTE = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @Autowired
    private RestClientFactory factory;

    @Autowired
    private Tracer tracer;

    @DynamicPropertySource
    static void clients(DynamicPropertyRegistry registry) {
        client(registry, "probe", REMOTE::baseUrl);
        client(registry, "bank", REMOTE::baseUrl);
        client(registry, "closed", () -> "http://localhost:" + closedPort());
        registry.add("platform.http.clients.incomplete.base-url", REMOTE::baseUrl);
    }

    private static void client(DynamicPropertyRegistry registry, String name, Supplier<Object> url) {
        String prefix = "platform.http.clients." + name;
        registry.add(prefix + ".base-url", url);
        registry.add(prefix + ".connect-timeout", () -> "1s");
        registry.add(prefix + ".read-timeout", () -> READ_TIMEOUT_MS + "ms");
    }

    @AfterEach
    void clearCallContext() {
        MDC.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void sendsTheCallContextWithAnInternalCall() {
        REMOTE.stubFor(get("/items/42").willReturn(okJson(ITEM_JSON)));
        MDC.put(CallContext.REQUEST_ID, REQUEST_ID);
        CallContext.bindClient(2000000020L, 30700047L);
        CallContext.bindChat("chat-17");
        CallContext.bindTurn("turn-3");
        LocaleContextHolder.setLocale(Locale.ENGLISH);

        Item item = factory.internalClient("probe", ItemApi.class).item("42");

        assertThat(item).isEqualTo(new Item("42", "ООО Альфа"));
        REMOTE.verify(getRequestedFor(urlEqualTo("/items/42"))
                .withHeader(HeaderNames.REQUEST_ID, equalTo(REQUEST_ID))
                .withHeader(HeaderNames.CLIENT_ID, equalTo("2000000020"))
                .withHeader(HeaderNames.USER_ID, equalTo("30700047"))
                .withHeader(HeaderNames.CHAT_ID, equalTo("chat-17"))
                .withHeader(HeaderNames.TURN_ID, equalTo("turn-3"))
                .withHeader(HeaderNames.ACCEPT_LANGUAGE, equalTo("en")));
    }

    @Test
    void continuesTheCurrentTraceInTheOutgoingCall() {
        REMOTE.stubFor(get("/items/42").willReturn(okJson(ITEM_JSON)));
        Span span = tracer.nextSpan().name("test-call").start();

        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            factory.internalClient("probe", ItemApi.class).item("42");
        } finally {
            span.end();
        }

        REMOTE.verify(getRequestedFor(urlEqualTo("/items/42"))
                .withHeader(HeaderNames.TRACEPARENT, matching("00-" + span.context().traceId() + "-[0-9a-f]{16}-[0-9a-f]{2}")));
    }

    @Test
    void sendsNoHeaderForAnIdentifierTheContextLacks() {
        REMOTE.stubFor(get("/items/42").willReturn(okJson(ITEM_JSON)));

        factory.internalClient("probe", ItemApi.class).item("42");

        REMOTE.verify(getRequestedFor(urlEqualTo("/items/42"))
                .withHeader(HeaderNames.REQUEST_ID, absent())
                .withHeader(HeaderNames.CLIENT_ID, absent())
                .withHeader(HeaderNames.USER_ID, absent())
                .withHeader(HeaderNames.CHAT_ID, absent())
                .withHeader(HeaderNames.TURN_ID, absent())
                .withHeader(HeaderNames.ACCEPT_LANGUAGE, absent()));
    }

    @Test
    void keepsAHeaderTheCallerSetExplicitly() {
        REMOTE.stubFor(get("/items/42").willReturn(okJson(ITEM_JSON)));
        CallContext.bindClient(2000000020L, 30700047L);
        RestClient client = factory.internalService("probe").build();

        client.get().uri("/items/42").header(HeaderNames.CLIENT_ID, "2000000030").retrieve().toBodilessEntity();

        REMOTE.verify(getRequestedFor(urlEqualTo("/items/42"))
                .withHeader(HeaderNames.CLIENT_ID, equalTo("2000000030"))
                .withHeader(HeaderNames.USER_ID, equalTo("30700047")));
    }

    @Test
    void sendsUnsupportedLanguageAsTheDefaultOne() {
        REMOTE.stubFor(get("/items/42").willReturn(okJson(ITEM_JSON)));
        LocaleContextHolder.setLocale(Locale.GERMAN);

        factory.internalClient("probe", ItemApi.class).item("42");

        REMOTE.verify(getRequestedFor(urlEqualTo("/items/42"))
                .withHeader(HeaderNames.ACCEPT_LANGUAGE, equalTo("ru")));
    }

    @Test
    void raisesAProblemOfAnotherServiceWithItsCodeTextAndMembers() {
        REMOTE.stubFor(get("/items/42").willReturn(aResponse()
                .withStatus(422)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .withBody("""
                        {"type": "about:blank", "title": "Unprocessable Content", "status": 422,
                         "detail": "Неверный код подтверждения.", "instance": "/internal/v1/payment-intents/i-1/confirm",
                         "code": "OTP_INVALID", "retryable": false, "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
                         "attemptsLeft": 2, "clarifications": [{"kind": "PAYER_ACCOUNT"}]}""")));
        ItemApi client = factory.internalClient("probe", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.errorCode().code()).isEqualTo("OTP_INVALID");
        assertThat(failure.errorCode().httpStatus()).isEqualTo(422);
        assertThat(failure.errorCode().retryable()).isFalse();
        assertThat(failure.hasCode(PaymentErrorCode.OTP_INVALID)).isTrue();
        assertThat(failure.remoteDetail()).isEqualTo("Неверный код подтверждения.");
        assertThat(failure.properties()).containsOnlyKeys("attemptsLeft", "clarifications");
        assertThat(failure.properties().get("attemptsLeft")).isEqualTo(2);
        assertThat(failure.properties().get("clarifications"))
                .isEqualTo(List.of(Map.of("kind", "PAYER_ACCOUNT")));
    }

    @Test
    void keepsTheRetryableFlagOfARemoteProblem() {
        REMOTE.stubFor(get("/items/42").willReturn(aResponse()
                .withStatus(502)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .withBody("""
                        {"status": 502, "detail": "Банк временно недоступен.", "code": "BANK_UNAVAILABLE",
                         "retryable": true}""")));
        ItemApi client = factory.internalClient("probe", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.hasCode(CommonErrorCode.BANK_UNAVAILABLE)).isTrue();
        assertThat(failure.errorCode().httpStatus()).isEqualTo(502);
        assertThat(failure.errorCode().retryable()).isTrue();
        assertThat(failure.properties()).isEmpty();
    }

    @Test
    void treatsAnErrorWithoutOurProblemDetailAsAnUnavailableDependency() {
        REMOTE.stubFor(get("/items/42").willReturn(aResponse()
                .withStatus(500)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_HTML_VALUE)
                .withBody("<html>Internal Server Error</html>")));
        ItemApi client = factory.internalClient("probe", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
        assertThat(failure.remoteDetail()).isNull();
    }

    @Test
    void treatsAJsonErrorWithoutACodeAsAnUnavailableDependency() {
        REMOTE.stubFor(get("/items/42").willReturn(aResponse()
                .withStatus(404)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody("""
                        {"status": 404, "error": "Not Found", "code": 404}""")));
        ItemApi client = factory.internalClient("probe", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    void usesTheCodeAsTheTextWhenARemoteProblemHasNoDetail() {
        REMOTE.stubFor(get("/items/42").willReturn(aResponse()
                .withStatus(409)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .withBody("""
                        {"status": 409, "code": "INTENT_EXPIRED"}""")));
        ItemApi client = factory.internalClient("probe", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.remoteDetail()).isEqualTo("INTENT_EXPIRED");
        assertThat(failure.errorCode().retryable()).isFalse();
    }

    @Test
    void raisesATimeoutCodeWhenTheResponseIsLate() {
        REMOTE.stubFor(get("/items/42").willReturn(okJson(ITEM_JSON).withFixedDelay(SLOWER_THAN_READ_TIMEOUT_MS)));
        ItemApi client = factory.internalClient("probe", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.DEPENDENCY_TIMEOUT);
        assertThat(failure.getCause()).isInstanceOf(IOException.class);
    }

    @Test
    void raisesAnUnavailableCodeWhenTheConnectionIsRefused() {
        ItemApi client = factory.internalClient("closed", ItemApi.class);

        ApiException failure = catchThrowableOfType(ApiException.class, () -> client.item("42"));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
        assertThat(failure.getCause()).isInstanceOf(IOException.class);
    }

    @Test
    void sendsNoInternalHeadersToAnExternalSystem() {
        REMOTE.stubFor(get("/api/v1/clients/2000000020").willReturn(okJson(ITEM_JSON)));
        MDC.put(CallContext.REQUEST_ID, REQUEST_ID);
        CallContext.bindClient(2000000020L, 30700047L);
        CallContext.bindChat("chat-17");
        RestClient bank = factory.externalSystem("bank", TransportErrorCodes.BANK).build();

        bank.get().uri("/api/v1/clients/2000000020").retrieve().toBodilessEntity();

        REMOTE.verify(getRequestedFor(urlEqualTo("/api/v1/clients/2000000020"))
                .withHeader(HeaderNames.REQUEST_ID, absent())
                .withHeader(HeaderNames.CLIENT_ID, absent())
                .withHeader(HeaderNames.USER_ID, absent())
                .withHeader(HeaderNames.CHAT_ID, absent()));
    }

    @Test
    void raisesTheCodesGivenForAnExternalSystem() {
        REMOTE.stubFor(get("/api/v1/clients/2000000020")
                .willReturn(okJson(ITEM_JSON).withFixedDelay(SLOWER_THAN_READ_TIMEOUT_MS)));
        RestClient bank = factory.externalSystem("bank", TransportErrorCodes.BANK).build();

        ApiException failure = catchThrowableOfType(ApiException.class,
                () -> bank.get().uri("/api/v1/clients/2000000020").retrieve().toBodilessEntity());

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.BANK_TIMEOUT);
    }

    @Test
    void leavesErrorResponsesOfAnExternalSystemToTheCaller() {
        REMOTE.stubFor(get("/api/v1/clients/1").willReturn(aResponse().withStatus(404).withBody("{}")));
        RestClient bank = factory.externalSystem("bank", TransportErrorCodes.BANK).build();

        assertThatThrownBy(() -> bank.get().uri("/api/v1/clients/1").retrieve().toBodilessEntity())
                .isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    @Test
    void streamsARequestBodyOfUnknownLength() {
        REMOTE.stubFor(post("/uploads").willReturn(aResponse().withStatus(204)));
        byte[] audio = "voice-recording".repeat(1_000).getBytes(StandardCharsets.UTF_8);
        RestClient client = factory.internalService("probe").build();

        client.post().uri("/uploads")
                .contentType(MediaType.parseMediaType("audio/webm"))
                .body(new InputStreamResource(new ByteArrayInputStream(audio)))
                .retrieve()
                .toBodilessEntity();

        REMOTE.verify(postRequestedFor(urlEqualTo("/uploads"))
                .withHeader(HttpHeaders.UPGRADE, absent())
                .withHeader(HttpHeaders.TRANSFER_ENCODING, equalTo("chunked"))
                .withHeader(HttpHeaders.CONTENT_LENGTH, absent())
                .withRequestBody(equalTo(new String(audio, StandardCharsets.UTF_8))));
    }

    @Test
    void refusesAClientThatIsNotConfigured() {
        assertThatThrownBy(() -> factory.internalService("unknown"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'unknown'")
                .hasMessageContaining("platform.http.clients.unknown.base-url");
    }

    @Test
    void refusesAClientWithoutTimeouts() {
        assertThatThrownBy(() -> factory.externalSystem("incomplete", TransportErrorCodes.BANK))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-timeout");
    }

    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot reserve a port", failure);
        }
    }

    interface ItemApi {

        @GetExchange("/items/{id}")
        Item item(@PathVariable String id);
    }

    record Item(String id, String name) {
    }
}
