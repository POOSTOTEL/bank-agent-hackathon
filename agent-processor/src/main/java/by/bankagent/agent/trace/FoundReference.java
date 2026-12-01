package by.bankagent.agent.trace;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An object of the bank a step found, kept so that a later turn can refer to it without searching again.
 *
 * @param stepId     step that found the object
 * @param attributes identifiers and a few describing fields, for example {@code counterpartyId} and {@code name}
 */
public record FoundReference(ReferenceKind kind, String stepId, Map<String, Object> attributes) {

    public static final String INTENT_ID = "intentId";
    public static final String INTENT_STATUS = "status";
    public static final String INTENT_EXPIRES_AT = "expiresAt";

    public FoundReference {
        attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}
