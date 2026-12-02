package by.bankagent.contracts.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import by.bankagent.contracts.agent.tool.PreparePaymentParams;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.bankadapter.SignPaymentRequest;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.support.Components;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PaymentContractTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    /** A prepare request carries a reference to the source, never the recipient's requisites. */
    @Test
    void prepareRequestHasNoRecipientRequisites() {
        assertThat(Components.jsonNames(PreparePaymentRequest.class)).containsExactly(
                "chatId", "basedOnDocumentId", "counterpartyId", "counterpartyAccountChoice",
                "amount", "purpose", "payerAccount", "currency", "turnId");
    }

    @Test
    void prepareToolParametersHaveNoRecipientRequisites() {
        assertThat(Components.jsonNames(PreparePaymentParams.class)).containsExactly(
                "basedOnDocumentId", "counterpartyId", "counterpartyAccountChoice",
                "amount", "purpose", "payerAccount", "currency");
    }

    @Test
    void confirmationRequestDoesNotPrintTheOtp() {
        ConfirmPaymentRequest request = new ConfirmPaymentRequest("123456", "a1b2c3");

        assertThat(request).hasToString("ConfirmPaymentRequest[otp=***, requisitesHash=a1b2c3]");
    }

    @Test
    void signatureRequestDoesNotPrintTheOtp() {
        assertThat(new SignPaymentRequest("123456")).hasToString("SignPaymentRequest[otp=***]");
    }

    @Test
    void intentSurvivesJsonRoundTripWithAmountsAsStrings() {
        PaymentIntent intent = awaitingIntent();

        String json = mapper.writeValueAsString(intent);

        assertThat(json).contains("\"amount\":\"1250.00\"")
                .contains("\"shortfall\":\"1232.00\"")
                .contains("\"expiresAt\":\"2026-12-01T10:05:00Z\"")
                .contains("\"closeReason\":null");
        assertThat(mapper.readValue(json, PaymentIntent.class)).isEqualTo(intent);
    }

    @Test
    void auditPayloadIsBuiltFromTheIntentSnapshot() {
        PaymentIntent intent = awaitingIntent();

        assertThat(PaymentEventPayload.of(intent)).isEqualTo(new PaymentEventPayload(
                "7b0c1f0e-0000-4000-8000-000000000001",
                20095300L,
                Money.parse("1250.00"),
                "BYN",
                "ООО Альфа",
                "200000101",
                "BY02BPSB30121962750139330000",
                "BY02BPSB30121962750139330010",
                "Оплата по договору № 12",
                "a1b2c3",
                PaymentIntentStatus.AWAITING_CONFIRMATION,
                null,
                null));
    }

    @Test
    void auditPayloadCarriesCloseReasonAndBankReference() {
        PaymentIntent awaiting = awaitingIntent();
        PaymentIntent cancelled = new PaymentIntent(
                awaiting.intentId(), awaiting.clientId(), awaiting.chatId(), PaymentIntentStatus.CANCELLED,
                PaymentIntentCloseReason.SUPERSEDED, awaiting.requisites(), awaiting.requisitesHash(),
                awaiting.requisiteSources(), awaiting.warnings(), awaiting.documentId(), PaymentStatus.READY_TO_SIGN,
                "IFT0000020095300", 3, awaiting.createdAt(), awaiting.expiresAt(), Instant.parse("2026-12-01T10:01:00Z"));

        PaymentEventPayload payload = PaymentEventPayload.of(cancelled);

        assertThat(payload.status()).isEqualTo(PaymentIntentStatus.CANCELLED);
        assertThat(payload.closeReason()).isEqualTo(PaymentIntentCloseReason.SUPERSEDED);
        assertThat(payload.bankReference()).isEqualTo("IFT0000020095300");
    }

    private static PaymentIntent awaitingIntent() {
        PaymentRecipient recipient = new PaymentRecipient(
                "ООО Альфа", "200000101", "BY02BPSB30121962750139330000", "ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X");
        PaymentRequisites requisites = new PaymentRequisites(
                Money.parse("1250"), "BYN", "Оплата по договору № 12", "BY02BPSB30121962750139330010", recipient);
        return new PaymentIntent(
                "7b0c1f0e-0000-4000-8000-000000000001",
                2000000020L,
                "chat-1",
                PaymentIntentStatus.AWAITING_CONFIRMATION,
                null,
                requisites,
                "a1b2c3",
                List.of(new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, SourceRef.paymentDocument(20095192L, null))),
                List.of(new PaymentWarning(PaymentWarningCode.INSUFFICIENT_FUNDS, "Недостаточно средств",
                        Money.parse("18"), Money.parse("1250"), Money.parse("1232"))),
                20095300L,
                PaymentStatus.READY_TO_SIGN,
                null,
                3,
                Instant.parse("2026-12-01T10:00:00Z"),
                Instant.parse("2026-12-01T10:05:00Z"),
                null);
    }
}
