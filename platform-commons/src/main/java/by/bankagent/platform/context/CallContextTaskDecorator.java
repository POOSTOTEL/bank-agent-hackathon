package by.bankagent.platform.context;

import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskDecorator;

/**
 * Carries the call context (MDC and the request language) to the thread that runs a task. Set it on
 * every executor whose tasks call other services or publish audit events on behalf of a request.
 */
public class CallContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        Map<String, String> callerMdc = MDC.getCopyOfContextMap();
        LocaleContext callerLocale = LocaleContextHolder.getLocaleContext();
        return () -> {
            Map<String, String> workerMdc = MDC.getCopyOfContextMap();
            LocaleContext workerLocale = LocaleContextHolder.getLocaleContext();
            restore(callerMdc, callerLocale);
            try {
                task.run();
            } finally {
                restore(workerMdc, workerLocale);
            }
        };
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
