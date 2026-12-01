package by.bankagent.mock.fault;

import java.time.Duration;

import by.bankagent.mock.common.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

record FaultRequest(@Nullable Integer status, @Nullable Integer times, @Nullable Long delayMs) {

    Fault toFault() {
        long delay = delayMs == null ? 0 : delayMs;
        if (status != null && (status < 400 || HttpStatus.resolve(status) == null)) {
            throw ApiException.badRequest("Поле status должно быть известным кодом ошибки HTTP от 400 до 599");
        }
        if (times != null && times < 1) {
            throw ApiException.badRequest("Поле times должно быть положительным");
        }
        if (delay < 0) {
            throw ApiException.badRequest("Поле delayMs не может быть отрицательным");
        }
        if (status == null && delay == 0) {
            throw ApiException.badRequest("Укажите status и/или delayMs");
        }
        return new Fault(status == null ? null : HttpStatus.valueOf(status), times, Duration.ofMillis(delay));
    }
}
