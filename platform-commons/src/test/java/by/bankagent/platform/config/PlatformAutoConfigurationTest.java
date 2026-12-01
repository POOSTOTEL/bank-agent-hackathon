package by.bankagent.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;

import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.UserMessagePayload;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.audit.AuditTransport;
import by.bankagent.platform.context.CallContextFilter;
import by.bankagent.platform.error.ApiExceptionHandler;
import by.bankagent.platform.error.ErrorMessages;
import by.bankagent.platform.http.RestClientFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.LocaleResolver;

class PlatformAutoConfigurationTest {

    private static final AutoConfigurations PLATFORM =
            AutoConfigurations.of(PlatformAutoConfiguration.class, RestClientAutoConfiguration.class);
    private static final String[] AUDIT_SETTINGS = {
            "platform.audit.topic=audit.events.v1",
            "platform.audit.queue-capacity=10",
            "platform.audit.send-timeout=500ms",
            "platform.audit.shutdown-timeout=1s"};
    private static final Duration CALLER_PATIENCE = Duration.ofMillis(500);

    private final WebApplicationContextRunner webService = new WebApplicationContextRunner()
            .withConfiguration(PLATFORM)
            .withPropertyValues(AUDIT_SETTINGS)
            .withPropertyValues("platform.audit.enabled=false");

    @Test
    void givesAWebServiceThePlatformBeans() {
        webService.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ErrorMessages.class);
            assertThat(context).hasSingleBean(RestClientFactory.class);
            assertThat(context).hasSingleBean(AuditTransport.class);
            assertThat(context).hasSingleBean(AuditPublisher.class);
            assertThat(context).hasSingleBean(ApiExceptionHandler.class);
            assertThat(context).hasSingleBean(CallContextFilter.class);
            assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC);
        });
    }

    @Test
    void resolvesTheRequestLanguageToRussianUnlessEnglishIsAsked() {
        webService.run(context -> {
            LocaleResolver resolver = context.getBean(DispatcherServlet.LOCALE_RESOLVER_BEAN_NAME, LocaleResolver.class);

            assertThat(resolver.resolveLocale(requestWithLanguage(null))).isEqualTo(Locale.of("ru"));
            assertThat(resolver.resolveLocale(requestWithLanguage("en-GB"))).isEqualTo(Locale.ENGLISH);
            assertThat(resolver.resolveLocale(requestWithLanguage("fr"))).isEqualTo(Locale.of("ru"));
        });
    }

    @Test
    void leavesWebBeansOutOfANonWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(PLATFORM)
                .withPropertyValues(AUDIT_SETTINGS)
                .withPropertyValues("platform.audit.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(AuditPublisher.class);
                    assertThat(context).hasSingleBean(RestClientFactory.class);
                    assertThat(context).doesNotHaveBean(ApiExceptionHandler.class);
                    assertThat(context).doesNotHaveBean(CallContextFilter.class);
                });
    }

    @Test
    void letsAServiceReplaceTheClock() {
        Clock fixed = Clock.fixed(Instant.parse("2026-12-01T10:15:30Z"), ZoneOffset.UTC);

        webService.withBean(Clock.class, () -> fixed)
                .run(context -> assertThat(context.getBean(Clock.class)).isSameAs(fixed));
    }

    @Test
    void startsAndPublishesWithoutDelayWhileKafkaIsUnavailable() {
        new WebApplicationContextRunner()
                .withConfiguration(PLATFORM)
                .withPropertyValues(AUDIT_SETTINGS)
                .withPropertyValues("platform.audit.enabled=true", "platform.audit.bootstrap-servers=localhost:1")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AuditPublisher publisher = context.getBean(AuditPublisher.class);

                    long startedAt = System.nanoTime();
                    assertThatCode(() -> publisher.publish(
                            AuditEventType.USER_MESSAGE, new UserMessagePayload("m-1", "Привет", MessageChannel.TEXT)))
                            .doesNotThrowAnyException();

                    assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(CALLER_PATIENCE);
                });
    }

    @Test
    void failsFastWhenAuditIsEnabledWithoutBrokers() {
        new WebApplicationContextRunner()
                .withConfiguration(PLATFORM)
                .withPropertyValues(AUDIT_SETTINGS)
                .withPropertyValues("platform.audit.enabled=true")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("platform.audit.bootstrap-servers"));
    }

    private static MockHttpServletRequest requestWithLanguage(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (acceptLanguage != null) {
            request.addHeader("Accept-Language", acceptLanguage);
        }
        return request;
    }
}
