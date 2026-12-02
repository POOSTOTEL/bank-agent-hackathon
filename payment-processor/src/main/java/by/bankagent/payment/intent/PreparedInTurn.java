package by.bankagent.payment.intent;

/**
 * The intent a dialog turn has prepared.
 *
 * @param requestFingerprint {@link PreparationTurn#requestFingerprint()} of the request that prepared it
 */
public record PreparedInTurn(Intent intent, String requestFingerprint) {
}
