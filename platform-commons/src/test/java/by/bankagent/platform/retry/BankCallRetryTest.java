package by.bankagent.platform.retry;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.util.Map;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.http.RestClientFactory;
import by.bankagent.platform.http.TransportErrorCodes;
import by.bankagent.platform.support.TestApplication;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

/**
 * The retry of {@code bank-adapter} as a whole: a client of an external system that maps 5xx to a
 * retryable code and 4xx to a final one, wrapped into {@link TransientRetry}.
 */
@SpringBootTest(classes = TestApplication.class)
class BankCallRetryTest {

    private static final String BALANCE_URL = "/api/v1/accounts/BY23BPSB30121962750139330010/balance";
    private static final String BALANCE_JSON = """
            {"balance": "24950.00"}""";
    private static final String FLAKY_BANK = "flaky-bank";
    private static final int ATTEMPTS = 3;
    private static final int READ_TIMEOUT_MS = 300;

    @RegisterExtension
    static final WireMockExtension BANK = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @Autowired
    private RestClientFactory factory;

    private RestClient bank;
    private RetryTemplate retry;

    @DynamicPropertySource
    static void bankClient(DynamicPropertyRegistry registry) {
        registry.add("platform.http.clients.bank.base-url", BANK::baseUrl);
        registry.add("platform.http.clients.bank.connect-timeout", () -> "1s");
        registry.add("platform.http.clients.bank.read-timeout", () -> READ_TIMEOUT_MS + "ms");
    }

    @BeforeEach
    void createClient() {
        bank = factory.externalSystem("bank", TransportErrorCodes.BANK)
                .defaultStatusHandler(HttpStatusCode::is5xxServerError, (request, response) -> {
                    throw new ApiException(CommonErrorCode.BANK_UNAVAILABLE);
                })
                .defaultStatusHandler(HttpStatusCode::is4xxClientError, (request, response) -> {
                    throw new ApiException(CommonErrorCode.BANK_REJECTED_REQUEST);
                })
                .build();
        retry = TransientRetry.template(
                new RetrySettings(ATTEMPTS, Duration.ofMillis(10), 2.0, Duration.ofMillis(50)));
    }

    @Test
    void repeatsTheCallAfterServerErrorsAndReturnsTheLateSuccess() {
        BANK.stubFor(get(BALANCE_URL).inScenario(FLAKY_BANK).whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(500)).willSetStateTo("second"));
        BANK.stubFor(get(BALANCE_URL).inScenario(FLAKY_BANK).whenScenarioStateIs("second")
                .willReturn(aResponse().withStatus(503)).willSetStateTo("recovered"));
        BANK.stubFor(get(BALANCE_URL).inScenario(FLAKY_BANK).whenScenarioStateIs("recovered")
                .willReturn(okJson(BALANCE_JSON)));

        Map<String, String> balance = retry.invoke(this::readBalance);

        assertThat(balance).containsEntry("balance", "24950.00");
        BANK.verify(3, getRequestedFor(urlEqualTo(BALANCE_URL)));
    }

    @Test
    void reportsTheBankUnavailableAfterTheLastAttempt() {
        BANK.stubFor(get(BALANCE_URL).willReturn(aResponse().withStatus(500)));

        ApiException failure = catchThrowableOfType(ApiException.class, () -> retry.invoke(this::readBalance));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.BANK_UNAVAILABLE);
        BANK.verify(ATTEMPTS, getRequestedFor(urlEqualTo(BALANCE_URL)));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404, 409, 422})
    void doesNotRepeatAClientError(int status) {
        BANK.stubFor(get(BALANCE_URL).willReturn(aResponse().withStatus(status)));

        ApiException failure = catchThrowableOfType(ApiException.class, () -> retry.invoke(this::readBalance));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.BANK_REJECTED_REQUEST);
        BANK.verify(1, getRequestedFor(urlEqualTo(BALANCE_URL)));
    }

    @Test
    void repeatsTheCallAfterATimeout() {
        BANK.stubFor(get(BALANCE_URL).inScenario(FLAKY_BANK).whenScenarioStateIs(STARTED)
                .willReturn(okJson(BALANCE_JSON).withFixedDelay(READ_TIMEOUT_MS * 5)).willSetStateTo("recovered"));
        BANK.stubFor(get(BALANCE_URL).inScenario(FLAKY_BANK).whenScenarioStateIs("recovered")
                .willReturn(okJson(BALANCE_JSON)));

        Map<String, String> balance = retry.invoke(this::readBalance);

        assertThat(balance).containsEntry("balance", "24950.00");
        BANK.verify(2, getRequestedFor(urlEqualTo(BALANCE_URL)));
    }

    private Map<String, String> readBalance() {
        return bank.get().uri(BALANCE_URL).retrieve().body(new ParameterizedTypeReference<>() {
        });
    }
}
