package by.bankagent.mock.common;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Builds the error body in the format of the called method: the balance method has its own. */
@Component
class ErrorBodies {

    private final Clock clock;
    private final BankMockProperties properties;

    ErrorBodies(Clock clock, BankMockProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    Object of(HttpServletRequest request, HttpStatus status, String code, String message) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        if (request.getAttribute(BankOperation.REQUEST_ATTRIBUTE) instanceof BankOperation operation
                && operation.usesCodedErrors()) {
            String timestamp = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(now.atZone(properties.zone()));
            return new CodedError(timestamp, request.getHeader(RequestHeaders.REQUEST_ID),
                    new CodedError.Detail(code, message));
        }
        return new StandardError(now.toString(), status.value(), status.getReasonPhrase(), message,
                request.getRequestURI());
    }

    record StandardError(String timestamp, int status, String error, String message, String path) {
    }

    record CodedError(String timestamp, @Nullable String requestId, Detail error) {

        record Detail(String code, String message) {
        }
    }
}
