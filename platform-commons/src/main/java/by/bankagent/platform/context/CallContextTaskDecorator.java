package by.bankagent.platform.context;

import java.util.Map;

import io.opentelemetry.context.Context;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.core.task.TaskDecorator;

/**
 * Carries the call context (MDC, the request language and the trace) to the thread that runs a task. Set it
 * on every executor whose tasks call other services or publish audit events on behalf of a request.
 */
public class CallContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        Map<String, String> callerMdc = MDC.getCopyOfContextMap();
        // Resolved now: the request's own locale context reads the request, which may be gone when the task runs.
        LocaleContext callerLocale = new SimpleLocaleContext(LocaleContextHolder.getLocale());
        Runnable withCallContext = () -> {
            Map<String, String> workerMdc = MDC.getCopyOfContextMap();
            LocaleContext workerLocale = LocaleContextHolder.getLocaleContext();
            restore(callerMdc, callerLocale);
            try {
                task.run();
            } finally {
                restore(workerMdc, workerLocale);
            }
        };
        // The trace lives in the OpenTelemetry context: without it outgoing calls and audit events of the task
        // would start a trace of their own.
        return Context.current().wrap(withCallContext);
    }

    private static void restore(@Nullable Map<String, String> mdc, @Nullable LocaleContext locale) {
        if (mdc == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(mdc);
        }
        LocaleContextHolder.setLocaleContext(locale);
    }
}
