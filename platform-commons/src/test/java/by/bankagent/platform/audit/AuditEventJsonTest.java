package by.bankagent.platform.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class AuditEventJsonTest {

    private static final JsonMapper PLAIN_MAPPER = JsonMapper.builder().build();

    @ParameterizedTest
    @EnumSource(AuditEventType.class)
    void readsBackEveryEventTypeWithItsTypedPayload(AuditEventType type) {
        AuditEvent event = AuditEvents.ofType(type);

        AuditEvent restored = AuditEventJson.read(AuditEventJson.write(event));

        assertThat(restored).isEqualTo(event);
        assertThat(restored.payload()).isInstanceOf(type.payloadType());
    }

    @Test
    void writesAPlainObjectWithMoneyAsADecimalString() {
        JsonNode json = PLAIN_MAPPER.readTree(AuditEventJson.write(AuditEvents.ofType(AuditEventType.PAYMENT_CONFIRMED)));

        assertThat(json.get("eventId").asString()).isEqualTo("7b0e7a52-3c3d-4f55-9a57-1f2f1c0a9d11");
        assertThat(json.get("occurredAt").asString()).isEqualTo("2026-12-01T10:15:30.123Z");
        assertThat(json.get("service").asString()).isEqualTo("payment-processor");
        assertThat(json.get("type").asString()).isEqualTo("PAYMENT_CONFIRMED");
        assertThat(json.get("clientId").asLong()).isEqualTo(2000000020L);
        assertThat(json.get("userId").asLong()).isEqualTo(30700047L);
        assertThat(json.get("chatId").asString()).isEqualTo("chat-17");
        assertThat(json.get("turnId").asString()).isEqualTo("turn-3");
        assertThat(json.get("traceId").asString()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        JsonNode payload = json.get("payload");
        assertThat(payload.get("amount").isString()).isTrue();
        assertThat(payload.get("amount").asString()).isEqualTo("1250.50");
        assertThat(payload.get("recipientUnp").asString()).isEqualTo("200000101");
        assertThat(payload.get("status").asString()).isEqualTo("CONFIRMED");
        assertThat(payload.propertyNames()).doesNotContain("@type", "type");
    }

    @Test
    void readsAnEventWithoutOptionalIdentifiers() {
        AuditEvent event = AuditEvents.outsideChat("e-1", null);

        AuditEvent restored = AuditEventJson.read(AuditEventJson.write(event));

        assertThat(restored).isEqualTo(event);
        assertThat(restored.clientId()).isNull();
        assertThat(restored.chatId()).isNull();
    }

    @Test
    void anyMapperWithTheModuleReadsAnEvent() {
        JsonMapper mapper = JsonMapper.builder().addModule(AuditEventJson.module()).build();
        AuditEvent event = AuditEvents.ofType(AuditEventType.TOOL_CALL);

        AuditEvent restored = mapper.readValue(mapper.writeValueAsString(event), AuditEvent.class);

        assertThat(restored).isEqualTo(event);
    }

    @Test
    void rejectsAnEventOfAnUnknownType() {
        byte[] json = text(AuditEvents.ofType(AuditEventType.ERROR)).replace("\"ERROR\"", "\"PAYMENT_REFUNDED\"")
                .getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> AuditEventJson.read(json)).isInstanceOf(JacksonException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"eventId", "occurredAt", "service", "type", "payload"})
    void rejectsAnEventWithoutARequiredField(String field) {
        ObjectNode json = (ObjectNode) PLAIN_MAPPER.readTree(
                AuditEventJson.write(AuditEvents.ofType(AuditEventType.USER_MESSAGE)));
        json.remove(field);

        assertThatThrownBy(() -> AuditEventJson.read(PLAIN_MAPPER.writeValueAsBytes(json)))
                .isInstanceOf(JacksonException.class)
                .hasMessageContaining("'" + field + "'");
    }

    @Test
    void rejectsBytesThatAreNotJson() {
        assertThatThrownBy(() -> AuditEventJson.read("not an event".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(JacksonException.class);
    }

    private static String text(AuditEvent event) {
        return new String(AuditEventJson.write(event), StandardCharsets.UTF_8);
    }
}
