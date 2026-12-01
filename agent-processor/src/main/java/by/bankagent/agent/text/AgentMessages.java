package by.bankagent.agent.text;

import by.bankagent.platform.context.SupportedLocales;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;

/** Texts the agent composes itself, in the language of the current request: Russian unless English is asked for. */
@Component
public class AgentMessages {

    private static final String BUNDLE = "messages";

    private final ResourceBundleMessageSource source = new ResourceBundleMessageSource();

    public AgentMessages() {
        source.setBasename(BUNDLE);
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setFallbackToSystemLocale(false);
    }

    /** Language of the current request. */
    public Locale locale() {
        return SupportedLocales.nearest(LocaleContextHolder.getLocale());
    }

    public String text(String key, Object... arguments) {
        return source.getMessage(key, arguments, locale());
    }
}
