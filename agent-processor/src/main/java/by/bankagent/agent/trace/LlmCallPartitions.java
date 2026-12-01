package by.bankagent.agent.trace;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Keeps the monthly partitions of {@code llm_call} for the current and the next month in place. */
@Component
class LlmCallPartitions {

    private static final Logger log = LoggerFactory.getLogger(LlmCallPartitions.class);

    private final JdbcClient jdbc;
    private final Clock clock;

    LlmCallPartitions(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 3 * * *", zone = "UTC")
    void ensureUpcomingPartitions() {
        YearMonth current = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        try {
            ensurePartition(current);
            ensurePartition(current.plusMonths(1));
        } catch (Exception failure) {
            // Calls are still stored: the default partition takes them until the monthly one exists.
            log.error("Monthly partitions of llm_call were not created", failure);
        }
    }

    private void ensurePartition(YearMonth month) {
        // Identifiers and partition bounds cannot be bind parameters; both come from YearMonth, not from input.
        String name = "llm_call_y%04dm%02d".formatted(month.getYear(), month.getMonthValue());
        jdbc.sql("create table if not exists %s partition of llm_call for values from ('%s-01T00:00:00Z') to ('%s-01T00:00:00Z')"
                        .formatted(name, month, month.plusMonths(1)))
                .update();
    }
}
