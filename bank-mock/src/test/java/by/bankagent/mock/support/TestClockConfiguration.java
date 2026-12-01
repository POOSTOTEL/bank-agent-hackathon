package by.bankagent.mock.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces time-dependent collaborators with controllable ones. */
@TestConfiguration
public class TestClockConfiguration {

    @Bean
    @Primary
    MutableClock mutableClock() {
        return new MutableClock();
    }

    @Bean
    @Primary
    RecordingPause recordingPause() {
        return new RecordingPause();
    }
}
