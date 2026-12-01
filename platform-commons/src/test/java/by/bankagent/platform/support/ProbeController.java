package by.bankagent.platform.support;

import java.util.List;
import java.util.Map;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.RemoteErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints that expose what the platform did with a request: the MDC it filled and the errors it formats. */
@RestController
@RequestMapping("/probe")
public class ProbeController {

    public static final String REMOTE_DETAIL = "Срок подтверждения истёк. Подготовьте платёж заново.";
    public static final String INTERNAL_MESSAGE = "connection pool exhausted at db-primary";

    private final ProbeService probeService;

    ProbeController(ProbeService probeService) {
        this.probeService = probeService;
    }

    @GetMapping("/context")
    Map<String, String> context() {
        return MDC.getCopyOfContextMap();
    }

    @GetMapping("/failures/{kind}")
    void fail(@PathVariable String kind) {
        switch (kind) {
            case "common" -> throw new ApiException(CommonErrorCode.BANK_UNAVAILABLE);
            case "service" -> throw new ApiException(ProbeErrorCode.PROBE_LIMIT_EXCEEDED, 3);
            case "extension" -> throw new ApiException(CommonErrorCode.REQUISITE_INVALID)
                    .withProperty("missingRequisites", List.of("PAYMENT_PURPOSE", "COMMON_COLUMNS_AMOUNT"));
            case "remote" -> throw ApiException.remote(
                    new RemoteErrorCode("INTENT_EXPIRED", 409, false), REMOTE_DETAIL, Map.of("attemptsLeft", 2));
            case "untranslated" -> throw new ApiException(ProbeErrorCode.PROBE_UNTRANSLATED);
            default -> throw new IllegalStateException(INTERNAL_MESSAGE);
        }
    }

    @PostMapping("/orders")
    Order create(@Valid @RequestBody Order order) {
        return order;
    }

    @GetMapping("/orders")
    int list(@RequestParam @Max(100) int limit) {
        return limit;
    }

    @GetMapping("/pages")
    int page(@RequestParam int limit) {
        return probeService.pageSize(limit);
    }

    public record Order(@NotBlank String name, @Positive int count) {
    }
}
