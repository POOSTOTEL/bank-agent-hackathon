package by.bankagent.mock.common;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private final ErrorBodies errorBodies;

    ApiExceptionHandler(ErrorBodies errorBodies) {
        this.errorBodies = errorBodies;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> handleApiException(ApiException exception, HttpServletRequest request) {
        return respond(request, exception.status(), exception.code(), exception.getMessage());
    }

    /** Tomcat raises this while reading a query string that is not valid UTF-8. */
    @ExceptionHandler(InvalidParameterException.class)
    ResponseEntity<Object> handleUndecodableParameter(InvalidParameterException exception, HttpServletRequest request) {
        return respond(request, HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "Параметры запроса должны быть в кодировке UTF-8");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("Unexpected failure while handling {} {}", request.getMethod(), request.getRequestURI(), exception);
        return respond(request, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Внутренняя ошибка сервиса ДБО");
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return respond(servletRequest(request), HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "Некорректное значение параметра " + exception.getPropertyName() + ": " + exception.getValue());
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        return respond(servletRequest(request), HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "Некорректный синтаксис JSON или недопустимое значение поля в теле запроса");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        FieldError field = exception.getBindingResult().getFieldError();
        String detail = field == null ? "" : ": поле " + field.getField() + " " + field.getDefaultMessage();
        return respond(servletRequest(request), HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                "Некорректное тело запроса" + detail);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode,
            WebRequest request) {
        HttpStatus status = HttpStatus.valueOf(statusCode.value());
        return respond(servletRequest(request), status, status.name(), status.getReasonPhrase());
    }

    private ResponseEntity<Object> respond(HttpServletRequest request, HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(errorBodies.of(request, status, code, message));
    }

    private static HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }
}
