package by.bankagent.platform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.support.TestApplication;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(classes = TestApplication.class)
@ExtendWith(OutputCaptureExtension.class)
class StructuredLoggingTest {

    private static final Logger log = LoggerFactory.getLogger(StructuredLoggingTest.class);
    private static final String MESSAGE = "Intent i-1 expired";

    @Autowired
    private Tracer tracer;

    @AfterEach
    void clearCallContext() {
        MDC.clear();
    }

    @Test
    void writesJsonRecordsWithTheCallContextAndTraceAtTheTopLevel(CapturedOutput output) {
        CallContext.bindClient(2000000020L, 30700047L);
        CallContext.bindChat("chat-17");
        CallContext.bindTurn("turn-3");
        Span span = tracer.nextSpan().name("expiry").start();

        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            log.info("Intent {} expired", "i-1");
        } finally {
            span.end();
        }

        JsonNode logRecord = recordWithMessage(output.getOut());
        assertThat(logRecord.get("level").asString()).isEqualTo("INFO");
        assertThat(logRecord.get("logger_name").asString()).isEqualTo(StructuredLoggingTest.class.getName());
        assertThat(logRecord.get("clientId").asString()).isEqualTo("2000000020");
        assertThat(logRecord.get("userId").asString()).isEqualTo("30700047");
        assertThat(logRecord.get("chatId").asString()).isEqualTo("chat-17");
        assertThat(logRecord.get("turnId").asString()).isEqualTo("turn-3");
        assertThat(logRecord.get("traceId").asString()).isEqualTo(span.context().traceId());
        assertThat(logRecord.get("spanId").asString()).isEqualTo(span.context().spanId());
    }

    private static JsonNode recordWithMessage(String stdout) {
        JsonMapper mapper = JsonMapper.builder().build();
        return Arrays.stream(stdout.split("\\R"))
                .filter(line -> line.contains(MESSAGE))
                .map(mapper::readTree)
                .filter(node -> MESSAGE.equals(node.path("message").asString()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No JSON log record with the message in:\n" + stdout));
    }
}
