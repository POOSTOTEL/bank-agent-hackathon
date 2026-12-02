package by.bankagent.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.bankadapter.CreatePaymentDraftRequest;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.SignPaymentRequest;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.forecast.ForecastRequest;
import by.bankagent.contracts.forecast.PlannedPayment;
import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RequestValidationTest {

    private static final ValidatorFactory FACTORY = Validation.byDefaultProvider()
            .configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory();

    private final Validator validator = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void completeDraftRequestIsValid() {
        assertThat(invalidFields(draft(recipient("ООО Альфа", "200000101")))).isEmpty();
    }

    @Test
    void draftRequestRequiresEveryRecipientRequisite() {
        CreatePaymentDraftRequest request = draft(new PaymentRecipient(" ", "200000101", "", "Банк", null));

        assertThat(invalidFields(request))
                .containsExactlyInAnyOrder("recipient.name", "recipient.account", "recipient.bankBic");
    }

    @Test
    void draftRequestRequiresPayerAmountPurposeAndRecipient() {
        CreatePaymentDraftRequest request = new CreatePaymentDraftRequest(null, null, " ", null, null, null, null,
                null, null);

        assertThat(invalidFields(request)).containsExactlyInAnyOrder("payerAccount", "amount", "purpose", "recipient");
    }

    @Test
    void prepareRequestRequiresOnlyTheChat() {
        assertThat(invalidFields(new PreparePaymentRequest("chat-1", null, null, null, null, null, null, null, null)))
                .isEmpty();
        assertThat(invalidFields(new PreparePaymentRequest("", 1L, null, null, Money.parse("-5"), null, null, null, null)))
                .containsExactly("chatId");
    }

    @Test
    void prepareRequestAcceptsOnlyAnIsoCurrencyCodeAndADialogTurnId() {
        assertThat(invalidFields(new PreparePaymentRequest(
                "chat-1", 1L, null, null, null, null, null, "USD", "turn-1:a"))).isEmpty();
        assertThat(invalidFields(new PreparePaymentRequest(
                "chat-1", 1L, null, null, null, null, null, "usd", "turn 1")))
                .containsExactlyInAnyOrder("currency", "turnId");
        assertThat(invalidFields(new PreparePaymentRequest(
                "chat-1", 1L, null, null, null, null, null, "рубли", null))).containsExactly("currency");
    }

    @Test
    void confirmationAndSignatureRequireTheirFields() {
        assertThat(invalidFields(new ConfirmPaymentRequest("", " "))).containsExactlyInAnyOrder("otp", "requisitesHash");
        assertThat(invalidFields(new ConfirmPaymentRequest("123456", "hash"))).isEmpty();
        assertThat(invalidFields(new SignPaymentRequest(null))).containsExactly("otp");
    }

    @ParameterizedTest
    @CsvSource({"0, false", "1, true", "100, true", "101, false"})
    void paymentSearchLimitIsBetweenOneAndOneHundred(int limit, boolean valid) {
        PaymentSearchRequest request = new PaymentSearchRequest(null, null, null, null, null, null, null, null, limit);

        assertThat(invalidFields(request).isEmpty()).isEqualTo(valid);
    }

    @Test
    void paymentSearchWithoutFiltersIsValid() {
        assertThat(invalidFields(new PaymentSearchRequest(null, null, null, null, null, null, null, null, null)))
                .isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0, false", "1, true", "20, true", "21, false"})
    void counterpartyResolveLimitIsBetweenOneAndTwenty(int limit, boolean valid) {
        assertThat(invalidFields(new ResolveCounterpartyRequest("Альфа", limit)).isEmpty()).isEqualTo(valid);
    }

    @Test
    void counterpartyResolveWithoutQueryListsTheDirectory() {
        assertThat(invalidFields(new ResolveCounterpartyRequest(null, null))).isEmpty();
        assertThat(invalidFields(new ResolveCounterpartyRequest(" ", null))).isEmpty();
    }

    @Test
    void forecastRequestValidatesHorizonAndPlannedPayments() {
        ForecastRequest request = new ForecastRequest(0, null, null, List.of(new PlannedPayment(null, null, null)));

        assertThat(invalidFields(request)).containsExactlyInAnyOrder("horizonDays", "plannedPayments[0].amount");
        assertThat(invalidFields(new ForecastRequest(null, null, null, null))).isEmpty();
        assertThat(new ForecastRequest(null, null, null, null).plannedPayments()).isEmpty();
    }

    @Test
    void turnRequestRequiresClientChatAndText() {
        assertThat(invalidFields(new TurnRequest(null, " ", "", null, null)))
                .containsExactlyInAnyOrder("clientId", "chatId", "text");
        assertThat(invalidFields(new TurnRequest(2000000020L, "chat-1", "Привет", null, null))).isEmpty();
    }

    @Test
    void dialogEventRequiresEveryField() {
        assertThat(invalidFields(new DialogEventRequest(null, "", null, null)))
                .containsExactlyInAnyOrder("clientId", "chatId", "type", "paymentIntent");
    }

    @Test
    void evalRunRequiresAtLeastOneNonBlankProfile() {
        assertThat(invalidFields(new EvalRunRequest(List.of()))).containsExactly("profiles");
        assertThat(invalidFields(new EvalRunRequest(null))).containsExactly("profiles");
        assertThat(invalidFields(new EvalRunRequest(List.of("default", " ")))).containsExactly("profiles[1].<list element>");
        assertThat(invalidFields(new EvalRunRequest(List.of("default", "stub")))).isEmpty();
    }

    private Set<String> invalidFields(Object request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    private static CreatePaymentDraftRequest draft(PaymentRecipient recipient) {
        return new CreatePaymentDraftRequest(
                "BY02BPSB30121962750139330010", Money.parse("100"), "Оплата по счёту № 1", recipient, null, null,
                null, null, null);
    }

    private static PaymentRecipient recipient(String name, String unp) {
        return new PaymentRecipient(name, unp, "BY02BPSB30121962750139330000", "ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X");
    }
}
