package by.bankagent.mock.common;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * Remembers results of successful idempotent operations. A repeated request returns the stored result;
 * the same key with other parameters is a conflict. Failed requests are not remembered and may be retried.
 */
@Component
public class IdempotencyRegistry implements Resettable {

    private final Map<Key, Entry> entries = new HashMap<>();

    @SuppressWarnings("unchecked")
    public synchronized <T> T execute(BankOperation operation, String key, Object parameters, Supplier<T> action) {
        Key entryKey = new Key(operation, key);
        Entry known = entries.get(entryKey);
        if (known == null) {
            T result = action.get();
            entries.put(entryKey, new Entry(parameters, result));
            return result;
        }
        if (!known.parameters().equals(parameters)) {
            throw ApiException.conflict("Повторный запрос с тем же X-Idempotency-Key, но с отличными параметрами");
        }
        return (T) known.result();
    }

    @Override
    public synchronized void reset() {
        entries.clear();
    }

    private record Key(BankOperation operation, String value) {
    }

    private record Entry(Object parameters, Object result) {
    }
}
