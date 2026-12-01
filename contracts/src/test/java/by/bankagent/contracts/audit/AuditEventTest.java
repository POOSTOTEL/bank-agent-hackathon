package by.bankagent.contracts.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import by.bankagent.contracts.common.BankOperation;
import org.junit.jupiter.api.Test;

class AuditEventTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void acceptsThePayloadOfItsType() {
        UserMessagePayload payload = new UserMessagePayload("m-1", "Переведи денег", MessageChannel.TEXT);

        AuditEvent event = event(AuditEventType.USER_MESSAGE, payload);

        assertThat(event.payload()).isSameAs(payload);
    }

    @Test
    void rejectsThePayloadOfAnotherType() {
        ErrorPayload payload = new ErrorPayload("BANK_UNAVAILABLE", "Банк недоступен", 502, true, "find_payments");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> event(AuditEventType.USER_MESSAGE, payload))
                .withMessageContaining("USER_MESSAGE")
                .withMessageContaining("UserMessagePayload")
                .withMessageContaining("ErrorPayload");
    }

    @Test
    void everyPaymentEventCarriesThePaymentPayload() {
        Set<AuditEventType> paymentEvents = EnumSet.of(
                AuditEventType.PAYMENT_DRAFT_PREPARED,
                AuditEventType.CONFIRMATION_REQUESTED,
                AuditEventType.PAYMENT_CONFIRMED,
                AuditEventType.PAYMENT_CANCELLED,
                AuditEventType.CONFIRMATION_EXPIRED);

        assertThat(Arrays.stream(AuditEventType.values())
                .filter(type -> type.payloadType() == PaymentEventPayload.class))
                .containsExactlyInAnyOrderElementsOf(paymentEvents);
    }

    @Test
    void otherEventsHaveTheirOwnPayloads() {
        assertThat(AuditEventType.USER_MESSAGE.payloadType()).isEqualTo(UserMessagePayload.class);
        assertThat(AuditEventType.AGENT_REPLY.payloadType()).isEqualTo(AgentReplyPayload.class);
        assertThat(AuditEventType.LLM_CALL.payloadType()).isEqualTo(LlmCallPayload.class);
        assertThat(AuditEventType.TOOL_CALL.payloadType()).isEqualTo(ToolCallPayload.class);
        assertThat(AuditEventType.BANK_API_CALL.payloadType()).isEqualTo(BankApiCallPayload.class);
        assertThat(AuditEventType.ERROR.payloadType()).isEqualTo(ErrorPayload.class);
        assertThat(AuditEventType.values()).hasSize(11);
    }

    @Test
    void bankCallPayloadTakesMethodAndTemplateFromTheOperation() {
        BankApiCallPayload payload = BankApiCallPayload.of(BankOperation.DOCUMENT_LIST, 500, 42L, 2, "BANK_UNAVAILABLE");

        assertThat(payload).isEqualTo(new BankApiCallPayload(
                BankOperation.DOCUMENT_LIST, "GET", "/api/v1/clients/{id}/documents", 500, 42L, 2, "BANK_UNAVAILABLE"));
    }

    @Test
    void topicNamesFollowTheArchitecture() {
        assertThat(AuditServiceApi.TOPIC).isEqualTo("audit.events.v1");
        assertThat(AuditServiceApi.DEAD_LETTER_TOPIC).isEqualTo("audit.events.v1.dlt");
    }

    private static AuditEvent event(AuditEventType type, AuditPayload payload) {
        return new AuditEvent("e-1", OCCURRED_AT, "chat-facade", type, 2000000020L, 30700047L, "chat-1", null, null,
                payload);
    }
}
