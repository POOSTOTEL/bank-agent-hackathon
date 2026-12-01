package by.bankagent.audit.journal;

import java.time.Clock;
import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Keeps the monthly partitions of the journal in place before events are written to them. */
@Component
public class JournalPartitions {

    private static final Logger log = LoggerFactory.getLogger(JournalPartitions.class);

    private final PartitionStore store;
    private final Clock clock;
    /** Partitions known to exist, so that a batch of events costs no query to the catalog. */
    private final Set<MonthPartition> existing = ConcurrentHashMap.newKeySet();

    public JournalPartitions(PartitionStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** Runs at startup and on schedule, so the next month is ready before its first event arrives. */
    public void createCurrentAndNext() {
        MonthPartition current = MonthPartition.of(clock.instant());
        ensure(Set.of(current, current.next()));
    }

    public void ensure(Collection<MonthPartition> partitions) {
        for (MonthPartition partition : partitions) {
            if (existing.contains(partition)) {
                continue;
            }
            store.createIfMissing(partition);
            existing.add(partition);
            log.info("Journal partition {} is in place", partition.tableName());
        }
    }
}
