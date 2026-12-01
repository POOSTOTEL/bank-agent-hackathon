package by.bankagent.audit.ingest;

/** Names in the dead-letter record why a readable event was not written to the journal. */
class EventRefusedException extends RuntimeException {

    EventRefusedException(String message) {
        super(message);
    }
}
