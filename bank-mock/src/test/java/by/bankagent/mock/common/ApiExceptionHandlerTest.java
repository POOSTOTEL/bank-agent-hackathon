package by.bankagent.mock.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import by.bankagent.mock.common.ErrorBodies.StandardError;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler(new ErrorBodies(
            Clock.fixed(Instant.parse("2026-12-01T09:00:00Z"), ZoneOffset.UTC),
            new BankMockProperties(ZoneId.of("Europe/Minsk"), null, null, null, null)));

    @Test
    void answersBadRequestWhenQueryParameterIsNotValidUtf8() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/clients/2000000020/counterparties");

        ResponseEntity<Object> response = handler.handleUndecodableParameter(
                new InvalidParameterException("Character decoding failed"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo(new StandardError("2026-12-01T09:00:00Z", 400, "Bad Request",
                "Параметры запроса должны быть в кодировке UTF-8", "/api/v1/clients/2000000020/counterparties"));
    }

    @Test
    void hidesDetailsOfUnexpectedFailureBehindInternalServerError() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/clients/2000000020");

        ResponseEntity<Object> response = handler.handleUnexpected(new IllegalStateException("boom"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo(new StandardError("2026-12-01T09:00:00Z", 500,
                "Internal Server Error", "Внутренняя ошибка сервиса ДБО", "/api/v1/clients/2000000020"));
    }
}
