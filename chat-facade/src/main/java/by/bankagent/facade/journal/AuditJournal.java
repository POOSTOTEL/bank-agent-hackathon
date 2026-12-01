package by.bankagent.facade.journal;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Function;

import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditServiceApi;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** The audit journal of one client, read from {@code audit-service} with the filters the UI sent as text. */
@Service
public class AuditJournal {

    private static final String TYPE_INVALID_KEY = "journal.type-invalid";
    private static final String INSTANT_INVALID_KEY = "journal.instant-invalid";

    private final AuditServiceClient auditService;
    private final FacadeTexts texts;

    public AuditJournal(AuditServiceClient auditService, FacadeTexts texts) {
        this.auditService = auditService;
        this.texts = texts;
    }

    public AuditEventPage events(
            long clientId,
            @Nullable String chatId,
            @Nullable String type,
            @Nullable String from,
            @Nullable String to,
            @Nullable String cursor,
            int limit) {
        return auditService.events(
                clientId,
                chatId,
                parsed(AuditServiceApi.PARAM_TYPE, type, AuditEventType::valueOf, TYPE_INVALID_KEY),
                parsed(AuditServiceApi.PARAM_FROM, from, Instant::parse, INSTANT_INVALID_KEY),
                parsed(AuditServiceApi.PARAM_TO, to, Instant::parse, INSTANT_INVALID_KEY),
                cursor,
                limit);
    }

    /** A filter sent in a wrong form is a validation error naming the field, not a malformed request. */
    private <T> @Nullable T parsed(String field, @Nullable String value, Function<String, T> parser, String messageKey) {
        if (value == null) {
            return null;
        }
        try {
            return parser.apply(value);
        } catch (IllegalArgumentException | DateTimeParseException unparsable) {
            throw new ApiException(CommonErrorCode.VALIDATION_FAILED, unparsable)
                    .withProperty(ProblemProperties.VIOLATIONS, List.of(new FieldViolation(field, texts.text(messageKey))));
        }
    }
}
