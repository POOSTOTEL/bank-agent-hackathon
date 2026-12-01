package by.bankagent.contracts.audit;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * @param items      newest first
 * @param nextCursor value for the {@code cursor} parameter of the next page; null on the last page
 */
public record AuditEventPage(List<AuditEvent> items, @Nullable String nextCursor) {

    public AuditEventPage {
        items = List.copyOf(items);
    }
}
