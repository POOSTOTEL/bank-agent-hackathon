package by.bankagent.platform.config;

import java.time.Clock;

import by.bankagent.platform.audit.AuditEventJson;
import by.bankagent.platform.context.CallContextFilter;
import by.bankagent.platform.context.SupportedLocales;
import by.bankagent.platform.error.ApiExceptionHandler;
import by.bankagent.platform.error.ErrorMessages;
import by.bankagent.platform.http.HttpClientProperties;
import by.bankagent.platform.http.RestClientFactory;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;
import tools.jackson.databind.JacksonModule;

/** Wires the platform into every Java service that has {@code platform-commons} on its classpath. */
@AutoConfiguration(beforeName = "org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration")
@EnableConfigurationProperties(HttpClientProperties.class)
@Import({AuditConfiguration.class, OtlpLogExportConfiguration.class})
public class PlatformAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean
    ErrorMessages errorMessages() {
        return new ErrorMessages();
    }

    @Bean
    @ConditionalOnMissingBean
    RestClientFactory restClientFactory(HttpClientProperties properties, ObjectProvider<RestClient.Builder> builders) {
        return new RestClientFactory(properties, builders);
    }

    @Bean
    JacksonModule auditEventJacksonModule() {
        return AuditEventJson.module();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        ApiExceptionHandler apiExceptionHandler(ErrorMessages errorMessages, ObjectProvider<Tracer> tracer) {
            return new ApiExceptionHandler(errorMessages, tracer);
        }

        @Bean
        CallContextFilter callContextFilter() {
            return new CallContextFilter();
        }

        /** Russian unless the request asks for English; any other language falls back to Russian. */
        @Bean(DispatcherServlet.LOCALE_RESOLVER_BEAN_NAME)
        @ConditionalOnMissingBean(name = DispatcherServlet.LOCALE_RESOLVER_BEAN_NAME)
        LocaleResolver localeResolver() {
            AcceptHeaderLocaleResolver resolver = new AcceptHeaderLocaleResolver();
            resolver.setSupportedLocales(SupportedLocales.ALL);
            resolver.setDefaultLocale(SupportedLocales.DEFAULT);
            return resolver;
        }
    }
}
