package by.bankagent.facade.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Locale;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.platform.error.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

class AuditJournalTest {

    private static final long CLIENT_ID = 2000000020L;
    private static final int LIMIT = 50;

    private final AuditServiceClient journalThatMustNotBeAsked =
            (clientId, chatId, type, from, to, cursor, limit) -> {
                throw new AssertionError("audit-service must not be asked for a malformed filter");
            };
    private final AuditJournal journal = new AuditJournal(journalThatMustNotBeAsked, new FacadeTexts());

    @BeforeEach
    void speakRussian() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("ru"));
    }

    @AfterEach
    void forgetLanguage() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void rejectsUnknownEventTypeNamingTheField() {
        assertThatThrownBy(() -> journal.events(CLIENT_ID, null, "NOPE", null, null, null, LIMIT))
                .isInstanceOfSatisfying(ApiException.class, rejection -> {
                    assertThat(rejection.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_FAILED);
                    assertThat(rejection.properties().get(ProblemProperties.VIOLATIONS))
                            .isEqualTo(List.of(new FieldViolation("type", "Неизвестный тип события.")));
                });
    }

    @Test
    void rejectsMalformedStartOfPeriodNamingTheField() {
        assertThatThrownBy(() -> journal.events(CLIENT_ID, null, null, "2026-11-23", null, null, LIMIT))
                .isInstanceOfSatisfying(ApiException.class, rejection -> assertThat(
                                rejection.properties().get(ProblemProperties.VIOLATIONS))
                        .isEqualTo(List.of(new FieldViolation("from",
                                "Момент времени должен быть в формате ISO-8601, например 2026-11-23T10:15:00Z."))));
    }

    @Test
    void rejectsMalformedEndOfPeriodNamingTheField() {
        assertThatThrownBy(() -> journal.events(CLIENT_ID, null, null, null, "вчера", null, LIMIT))
                .isInstanceOfSatisfying(ApiException.class, rejection -> assertThat(
                                ((List<?>) rejection.properties().get(ProblemProperties.VIOLATIONS)))
                        .extracting(violation -> ((FieldViolation) violation).field())
                        .containsExactly("to"));
    }
}
