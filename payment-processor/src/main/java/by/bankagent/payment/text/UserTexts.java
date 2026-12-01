package by.bankagent.payment.text;

import java.nio.charset.StandardCharsets;

import by.bankagent.platform.context.SupportedLocales;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;

/**
 * Texts shown to the user that are not error messages: warnings and search suggestions. They come from the
 * same {@code messages_<lang>.properties} as the error texts and follow the language of the current request.
 */
@Component
public class UserTexts {

    private static final String BUNDLE = "messages";

    private final ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();

    public UserTexts() {
        messageSource.setBasename(BUNDLE);
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
    }

    /**
     * @param arguments values for the placeholders; amounts and dates are passed as strings so that
     *                  they are not reformatted for the locale
     */
    public String text(String key, Object... arguments) {
        return messageSource.getMessage(key, arguments, SupportedLocales.nearest(LocaleContextHolder.getLocale()));
    }
}
