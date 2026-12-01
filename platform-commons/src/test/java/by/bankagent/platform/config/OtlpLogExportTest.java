package by.bankagent.platform.config;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;

import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.support.TestApplication;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.spi.FilterReply;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(classes = TestApplication.class)
@DirtiesContext
class OtlpLogExportTest {

    private static final Logger log = LoggerFactory.getLogger(OtlpLogExportTest.class);
    private static final String LOGS_PATH = "/v1/logs";
    private static final Duration EXPORT_WAIT = Duration.ofSeconds(15);

    @RegisterExtension
    static final WireMockExtension COLLECTOR = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void collector(DynamicPropertyRegistry registry) {
        registry.add("management.opentelemetry.logging.export.otlp.endpoint", () -> COLLECTOR.baseUrl() + LOGS_PATH);
        registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "100ms");
    }

    @AfterEach
    void clearCallContext() {
        MDC.clear();
    }

    @Test
    void exportsLogRecordsWithTheCallContextToTheCollector() {
        COLLECTOR.stubFor(post(LOGS_PATH).willReturn(aResponse().withStatus(200)));
        CallContext.bindChat("chat-otlp-17");

        log.info("Intent {} expired", "i-otlp-1");

        RequestPatternBuilder exportedRecord = postRequestedFor(urlEqualTo(LOGS_PATH))
                .withRequestBody(containing("Intent i-otlp-1 expired"))
                .withRequestBody(containing("chat-otlp-17"))
                .withRequestBody(containing("platform-test"));
        await().atMost(EXPORT_WAIT).untilAsserted(() -> COLLECTOR.verify(exportedRecord));
    }

    @Test
    void doesNotExportTheRecordsOfTheExporterItself() {
        OtlpLogAppender.ExporterOwnRecordsFilter filter = new OtlpLogAppender.ExporterOwnRecordsFilter();

        assertThat(filter.decide(recordOf("io.opentelemetry.exporter.internal.http.HttpExporter")))
                .isEqualTo(FilterReply.DENY);
        assertThat(filter.decide(recordOf("by.bankagent.payment.intent.IntentExpiry"))).isEqualTo(FilterReply.NEUTRAL);
        assertThat(filter.decide(recordOf("io.opentelemetryx.Other"))).isEqualTo(FilterReply.NEUTRAL);
    }

    @Test
    void attachesNoAppenderWhenNoCollectorIsConfigured() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PlatformAutoConfiguration.class))
                .withPropertyValues("platform.audit.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OtlpLogAppender.class));
    }

    @Test
    void attachesTheStartedAppenderToTheRootLogger() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();

        assertThat(context.getLogger(Logger.ROOT_LOGGER_NAME).getAppender(OtlpLogAppender.NAME))
                .isNotNull()
                .satisfies(appender -> assertThat(appender.isStarted()).isTrue());
    }

    private static LoggingEvent recordOf(String loggerName) {
        LoggingEvent event = new LoggingEvent();
        event.setLoggerName(loggerName);
        return event;
    }
}
