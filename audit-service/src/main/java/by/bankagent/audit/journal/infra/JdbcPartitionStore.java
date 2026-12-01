package by.bankagent.audit.journal.infra;

import by.bankagent.audit.journal.MonthPartition;
import by.bankagent.audit.journal.PartitionStore;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcPartitionStore implements PartitionStore {

    /** Any constant shared by the instances of the service: serializes partition creation between them. */
    private static final long CREATION_LOCK_KEY = 4_815_162_342L;

    private final JdbcClient jdbc;

    JdbcPartitionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** DDL takes no bind parameters: the table name and the bounds are built from a year and a month only. */
    @Override
    @Transactional
    public void createIfMissing(MonthPartition partition) {
        jdbc.sql("SELECT pg_advisory_xact_lock(:key)").param("key", CREATION_LOCK_KEY).query().singleRow();
        if (exists(partition)) {
            return;
        }
        String table = partition.tableName();
        jdbc.sql("CREATE TABLE %s PARTITION OF audit_event FOR VALUES FROM ('%s') TO ('%s')"
                .formatted(table, partition.from(), partition.to())).update();
        // TRUNCATE of a partition does not fire the statement trigger of the parent table.
        jdbc.sql("CREATE TRIGGER audit_event_no_truncate BEFORE TRUNCATE ON %s"
                .formatted(table) + " FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_event_change()").update();
    }

    private boolean exists(MonthPartition partition) {
        return jdbc.sql("SELECT to_regclass(:table) IS NOT NULL")
                .param("table", partition.tableName())
                .query(Boolean.class)
                .single();
    }
}
