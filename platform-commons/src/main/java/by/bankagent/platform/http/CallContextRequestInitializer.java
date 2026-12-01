package by.bankagent.platform.http;

import java.util.Locale;
import java.util.Optional;

import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.context.SupportedLocales;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestInitializer;

/**
 * Copies the call context of the current thread into the cross-cutting headers of an outgoing internal
 * call. An initializer is used instead of an interceptor because interceptors buffer the request body,
 * which would break streaming uploads.
 */
final class CallContextRequestInitializer implements ClientHttpRequestInitializer {

    @Override
    public void initialize(ClientHttpRequest request) {
        HttpHeaders headers = request.getHeaders();
        setIfAbsent(headers, HeaderNames.REQUEST_ID, CallContext.requestId());
        setIfAbsent(headers, HeaderNames.CLIENT_ID, CallContext.clientId().map(String::valueOf));
        setIfAbsent(headers, HeaderNames.USER_ID, CallContext.userId().map(String::valueOf));
        setIfAbsent(headers, HeaderNames.CHAT_ID, CallContext.chatId());
        setIfAbsent(headers, HeaderNames.TURN_ID, CallContext.turnId());
        setIfAbsent(headers, HeaderNames.ACCEPT_LANGUAGE, requestLanguage());
    }

    private static Optional<String> requestLanguage() {
        LocaleContext context = LocaleContextHolder.getLocaleContext();
        Locale locale = context == null ? null : context.getLocale();
        return Optional.ofNullable(locale).map(SupportedLocales::nearest).map(Locale::getLanguage);
    }

    private static void setIfAbsent(HttpHeaders headers, String name, Optional<String> value) {
        if (!headers.containsHeader(name)) {
            value.ifPresent(present -> headers.set(name, present));
        }
    }
}
