package by.bankagent.facade;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import by.bankagent.platform.context.SupportedLocales;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;

/** Texts the facade itself shows to the user, in the language of the current request. Error texts are not here. */
@Component
public class FacadeTexts {

    private static final String BUNDLE = "messages";

    private final ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();

    public FacadeTexts() {
        messageSource.setBasename(BUNDLE);
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
    }

    public String text(String key) {
        return messageSource.getMessage(key, null, requestLocale());
    }

    public static Locale requestLocale() {
        return SupportedLocales.nearest(LocaleContextHolder.getLocale());
    }
}
