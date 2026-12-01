package by.bankagent.mock.fault;

import java.time.Duration;

import by.bankagent.mock.common.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

/**
 * A failure the mock imitates for one bank operation.
 *
 * @param status         error to answer with; null means the call succeeds after the delay
 * @param remainingCalls how many more calls are affected; null means until the fault is removed
 */
record Fault(@Nullable HttpStatus status, @Nullable Integer remainingCalls, Duration delay) {

    Fault afterCall() {
        return remainingCalls == null ? this : new Fault(status, remainingCalls - 1, delay);
    }

    boolean isExhausted() {
        return remainingCalls != null && remainingCalls <= 0;
    }

    ApiException toException(HttpStatus errorStatus) {
        return switch (errorStatus) {
            case INTERNAL_SERVER_ERROR ->
                    new ApiException(errorStatus, "INTERNAL_ERROR", "Внутренняя ошибка сервиса ДБО");
            case BAD_GATEWAY ->
                    new ApiException(errorStatus, "ABS_UNAVAILABLE", "АБС недоступна или вернула некорректный ответ");
            case GATEWAY_TIMEOUT ->
                    new ApiException(errorStatus, "ABS_TIMEOUT", "Превышено время ожидания ответа от АБС");
            default ->
                    new ApiException(errorStatus, errorStatus.name(), "Имитация сбоя банка: HTTP " + errorStatus.value());
        };
    }
}
