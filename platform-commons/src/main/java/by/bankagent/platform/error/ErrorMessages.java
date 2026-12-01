package by.bankagent.platform.error;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.platform.context.SupportedLocales;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.ClassPathResource;

/**
 * Localized texts of error codes. A text is looked up by the key {@code error.<code>}: first in the
 * service's {@code messages_<lang>.properties}, then in {@code platform-messages_<lang>.properties}.
 */
public class ErrorMessages {

    private static final Logger log = LoggerFactory.getLogger(ErrorMessages.class);

    private static final String KEY_PREFIX = "error.";
    private static final String UNKNOWN_CODE_KEY = "error.unknown";
    private static final String SERVICE_BUNDLE = "messages";
    private static final String PLATFORM_BUNDLE = "platform-messages";

    private final ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();

    public ErrorMessages() {
        List<String> bundles = new ArrayList<>();
        if (serviceBundleExists()) {
            bundles.add(SERVICE_BUNDLE);
        }
        bundles.add(PLATFORM_BUNDLE);
        messageSource.setBasenames(bundles.toArray(String[]::new));
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
    }

    /** Text of the exception for the user: the remote text as received, otherwise the local text of the code. */
    public String detail(ApiException exception, Locale locale) {
        String remoteDetail = exception.remoteDetail();
        return remoteDetail != null ? remoteDetail : text(exception.errorCode(), locale, exception.messageArguments());
    }

    public String text(ErrorCode code, Locale locale, Object... arguments) {
        Locale supported = SupportedLocales.nearest(locale);
        String text = messageSource.getMessage(KEY_PREFIX + code.code(), arguments, null, supported);
        if (text != null) {
            return text;
        }
        log.warn("No message for error code {}: add the key {}{} to the message bundles",
                code.code(), KEY_PREFIX, code.code());
        return messageSource.getMessage(UNKNOWN_CODE_KEY, new Object[] {code.code()}, supported);
    }

    private static boolean serviceBundleExists() {
        return SupportedLocales.ALL.stream()
                .anyMatch(locale -> new ClassPathResource(SERVICE_BUNDLE + "_" + locale.getLanguage() + ".properties")
                        .exists());
    }
}
