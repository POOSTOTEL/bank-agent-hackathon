package by.bankagent.agent.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Replaces the two platform beans tests have to control: the clock and the audit transport. */
@TestConfiguration(proxyBeanMethods = false)
class TestBeans {

    @Bean
    TestClock testClock() {
        return new TestClock();
    }

    @Bean
    RecordingAuditTransport recordingAuditTransport() {
        return new RecordingAuditTransport();
    }
}
