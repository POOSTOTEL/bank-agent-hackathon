package by.bankagent.admin;

import java.nio.charset.StandardCharsets;

import by.bankagent.platform.context.SupportedLocales;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;

/** Texts the admin facade itself shows, in the language of the current request. Error texts are not here. */
@Component
public class AdminTexts {

    private static final String BUNDLE = "messages";

    private final ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();

    public AdminTexts() {
        messageSource.setBasename(BUNDLE);
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
    }

    public String text(String key) {
        return messageSource.getMessage(key, null, SupportedLocales.nearest(LocaleContextHolder.getLocale()));
    }
}
