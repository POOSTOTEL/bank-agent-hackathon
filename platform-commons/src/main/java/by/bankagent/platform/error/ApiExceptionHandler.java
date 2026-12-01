package by.bankagent.platform.error;

import java.net.URI;
import java.util.List;
import java.util.Locale;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.ProblemProperties;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * Answers every failed request with RFC 9457 {@code application/problem+json} extended with
 * {@code code}, {@code retryable} and {@code traceId}. The user never sees a stack trace or a bare code.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final int SERVER_ERROR_THRESHOLD = 500;

    /**
     * The contracts require the {@code type} member, while Spring leaves it out unless it is set.
     * Clients tell errors apart by {@code code}, so the RFC 9457 default is stated explicitly.
     */
    private static final URI BLANK_TYPE = URI.create("about:blank");

    private final ErrorMessages errorMessages;
    private final ObjectProvider<Tracer> tracer;

    public ApiExceptionHandler(ErrorMessages errorMessages, ObjectProvider<Tracer> tracer) {
        this.errorMessages = errorMessages;
        this.tracer = tracer;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> handleApiException(ApiException exception, HttpServletRequest request, Locale locale) {
        ErrorCode code = exception.errorCode();
        if (code.httpStatus() >= SERVER_ERROR_THRESHOLD) {
            log.warn("Request {} {} failed with {}", request.getMethod(), request.getRequestURI(), code.code(),
                    exception);
        } else {
            log.debug("Request {} {} rejected with {}", request.getMethod(), request.getRequestURI(), code.code());
        }
        ProblemDetail problem = problem(
                HttpStatusCode.valueOf(code.httpStatus()), code.code(), code.retryable(),
                errorMessages.detail(exception, locale), request);
        exception.properties().forEach(problem::setProperty);
        return respond(problem);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> handleConstraintViolation(
            ConstraintViolationException exception, HttpServletRequest request, Locale locale) {
        List<FieldViolation> violations = exception.getConstraintViolations().stream()
                .map(violation -> new FieldViolation(violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return respond(validationProblem(violations, request, locale));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception exception, HttpServletRequest request, Locale locale) {
        log.error("Unexpected failure while handling {} {}", request.getMethod(), request.getRequestURI(), exception);
        return respond(problem(CommonErrorCode.INTERNAL_ERROR, request, locale));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), String.valueOf(error.getDefaultMessage())))
                .toList();
        HttpServletRequest servletRequest = servletRequest(request);
        return respond(validationProblem(violations, servletRequest, locale(servletRequest)));
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        List<FieldViolation> violations = exception.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolation(
                                String.valueOf(result.getMethodParameter().getParameterName()),
                                String.valueOf(error.getDefaultMessage()))))
                .toList();
        HttpServletRequest servletRequest = servletRequest(request);
        return respond(validationProblem(violations, servletRequest, locale(servletRequest)));
    }

    /** Every other framework exception: the status is the framework's, the text is ours and localized. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, @Nullable Object body, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        HttpServletRequest servletRequest = servletRequest(request);
        CommonErrorCode code = codeOfFrameworkStatus(status);
        if (code == CommonErrorCode.INTERNAL_ERROR) {
            log.error("Framework failure while handling {} {}", servletRequest.getMethod(),
                    servletRequest.getRequestURI(), exception);
        } else {
            log.debug("Request {} {} rejected by the framework: {}", servletRequest.getMethod(),
                    servletRequest.getRequestURI(), exception.getMessage());
        }
        ProblemDetail problem = problem(status, code.code(), code.retryable(),
                errorMessages.text(code, locale(servletRequest)), servletRequest);
        return ResponseEntity.status(status).headers(headers).body(problem);
    }

    private ProblemDetail validationProblem(List<FieldViolation> violations, HttpServletRequest request, Locale locale) {
        ProblemDetail problem = problem(CommonErrorCode.VALIDATION_FAILED, request, locale);
        problem.setProperty(ProblemProperties.VIOLATIONS, violations);
        return problem;
    }

    private ProblemDetail problem(CommonErrorCode code, HttpServletRequest request, Locale locale) {
        return problem(HttpStatusCode.valueOf(code.httpStatus()), code.code(), code.retryable(),
                errorMessages.text(code, locale), request);
    }

    private ProblemDetail problem(
            HttpStatusCode status, String code, boolean retryable, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(BLANK_TYPE);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty(ProblemProperties.CODE, code);
        problem.setProperty(ProblemProperties.RETRYABLE, retryable);
        problem.setProperty(ProblemProperties.TRACE_ID, currentTraceId());
        return problem;
    }

    private @Nullable String currentTraceId() {
        Tracer available = tracer.getIfAvailable();
        Span span = available == null ? null : available.currentSpan();
        return span == null ? null : span.context().traceId();
    }

    private static CommonErrorCode codeOfFrameworkStatus(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return CommonErrorCode.INTERNAL_ERROR;
        }
        if (status.isSameCodeAs(HttpStatus.NOT_FOUND)) {
            return CommonErrorCode.NOT_FOUND;
        }
        if (status.isSameCodeAs(HttpStatus.METHOD_NOT_ALLOWED)) {
            return CommonErrorCode.METHOD_NOT_ALLOWED;
        }
        return CommonErrorCode.MALFORMED_REQUEST;
    }

    private static ResponseEntity<Object> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    private static Locale locale(HttpServletRequest request) {
        return RequestContextUtils.getLocale(request);
    }

    private static HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }
}
