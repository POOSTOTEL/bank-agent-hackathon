package by.bankagent.platform.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.filter.Filter;
import ch.qos.logback.core.spi.FilterReply;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * Copies every log record to the OpenTelemetry SDK, which exports it over OTLP together with the MDC
 * fields and the trace of the record; the console keeps its JSON output. Spring Boot configures the
 * exporter but not the Logback appender that feeds it.
 */
final class OtlpLogAppender implements SmartInitializingSingleton, DisposableBean {

    static final String NAME = "OTLP";
    private static final String ALL_MDC_KEYS = "*";

    private final OpenTelemetry openTelemetry;

    OtlpLogAppender(OpenTelemetry openTelemetry) {
        this.openTelemetry = openTelemetry;
    }

    @Override
    public void afterSingletonsInstantiated() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        OpenTelemetryAppender appender = new OpenTelemetryAppender();
        appender.setName(NAME);
        appender.setContext(context);
        appender.setCaptureMdcAttributes(ALL_MDC_KEYS);
        appender.setOpenTelemetry(openTelemetry);
        appender.addFilter(new ExporterOwnRecordsFilter());
        appender.start();
        rootLogger(context).addAppender(appender);
    }

    @Override
    public void destroy() {
        Logger root = rootLogger((LoggerContext) LoggerFactory.getILoggerFactory());
        if (root.getAppender(NAME) instanceof OpenTelemetryAppender appender) {
            root.detachAppender(appender);
            appender.stop();
        }
    }

    private static Logger rootLogger(LoggerContext context) {
        return context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    }

    /**
     * Keeps the SDK's own records out of the export: a failed export is logged, and exporting that
     * record would fail and be logged again for as long as the collector is down.
     */
    static final class ExporterOwnRecordsFilter extends Filter<ILoggingEvent> {

        private static final String SDK_LOGGER_PREFIX = "io.opentelemetry.";

        @Override
        public FilterReply decide(ILoggingEvent event) {
            return event.getLoggerName().startsWith(SDK_LOGGER_PREFIX) ? FilterReply.DENY : FilterReply.NEUTRAL;
        }
    }
}
