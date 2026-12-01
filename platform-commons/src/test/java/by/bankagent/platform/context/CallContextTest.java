package by.bankagent.platform.context;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;

class CallContextTest {

    private static final String REQUEST_ID = "5f0c1d2e-8a4b-4c6d-9e7f-0a1b2c3d4e5f";

    @AfterEach
    void clearContext() {
        MDC.clear();
    }

    @Test
    void isEmptyOutsideACall() {
        assertThat(CallContext.requestId()).isEmpty();
        assertThat(CallContext.clientId()).isEmpty();
        assertThat(CallContext.userId()).isEmpty();
        assertThat(CallContext.chatId()).isEmpty();
        assertThat(CallContext.turnId()).isEmpty();
    }

    @Test
    void bindsTheIdentifiersAServiceCreatesItself() {
        CallContext.bindClient(2000000020L, 30700047L);
        CallContext.bindChat("chat-17");
        CallContext.bindTurn("turn-3");

        assertThat(CallContext.clientId()).contains(2000000020L);
        assertThat(CallContext.userId()).contains(30700047L);
        assertThat(CallContext.chatId()).contains("chat-17");
        assertThat(CallContext.turnId()).contains("turn-3");
        assertThat(MDC.get("clientId")).isEqualTo("2000000020");
        assertThat(MDC.get("userId")).isEqualTo("30700047");
        assertThat(MDC.get("chatId")).isEqualTo("chat-17");
        assertThat(MDC.get("turnId")).isEqualTo("turn-3");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "chat 17", "chat\n17", "чат", "{chat}"})
    void rejectsADialogIdThatCouldBreakLogsOrHeaders(String malformed) {
        assertThatIllegalArgumentException().isThrownBy(() -> CallContext.bindChat(malformed));
        assertThatIllegalArgumentException().isThrownBy(() -> CallContext.bindTurn(malformed));
        assertThat(CallContext.chatId()).isEmpty();
        assertThat(CallContext.turnId()).isEmpty();
    }

    @Test
    void acceptsDialogIdsUpToSixtyFourCharacters() {
        String longest = "a".repeat(64);

        CallContext.bindChat(longest);

        assertThat(CallContext.chatId()).contains(longest);
        assertThatIllegalArgumentException().isThrownBy(() -> CallContext.bindChat(longest + "a"));
    }

    @Test
    void keepsAValidInboundRequestIdAndReplacesAnInvalidOne() {
        CallContext.bindInbound(REQUEST_ID, null, null, null, null);
        assertThat(CallContext.requestId()).contains(REQUEST_ID);

        CallContext.bindInbound("5f0c1d2e", null, null, null, null);
        assertThat(CallContext.requestId()).isPresent().get().isNotEqualTo("5f0c1d2e");
        assertThat(CallContext.requestId().orElseThrow()).hasSize(REQUEST_ID.length());
    }

    @Test
    void acceptsNumericIdsOfAtMostEighteenDigits() {
        CallContext.bindInbound(null, "123456789012345678", "1234567890123456789", null, null);

        assertThat(CallContext.clientId()).contains(123456789012345678L);
        assertThat(CallContext.userId()).isEmpty();
    }

    @Test
    void clearRemovesOnlyItsOwnKeys() {
        CallContext.bindInbound(REQUEST_ID, "2000000020", "30700047", "chat-17", "turn-3");
        MDC.put("traceId", "4bf92f3577b34da6a3ce929d0e0e4736");

        CallContext.clear();

        assertThat(CallContext.requestId()).isEmpty();
        assertThat(CallContext.clientId()).isEmpty();
        assertThat(CallContext.userId()).isEmpty();
        assertThat(CallContext.chatId()).isEmpty();
        assertThat(CallContext.turnId()).isEmpty();
        assertThat(MDC.get("traceId")).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
    }
}
