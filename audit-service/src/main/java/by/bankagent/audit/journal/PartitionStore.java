package by.bankagent.audit.journal;

public interface PartitionStore {

    /** Creates the partition unless it exists; safe to call concurrently from several instances. */
    void createIfMissing(MonthPartition partition);
}
