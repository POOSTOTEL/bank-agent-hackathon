package by.bankagent.payment.intent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import by.bankagent.contracts.payment.PreparePaymentRequest;

/**
 * The dialog turn a payment is prepared in. A turn prepares at most one payment: a different request in the
 * same turn is refused, and the same request repeated (a retry) gets the intent already prepared.
 *
 * @param turnId             id of the dialog turn
 * @param requestFingerprint hash of what was asked, which tells a retry from another payment
 */
public record PreparationTurn(String turnId, String requestFingerprint) {

    private static final String ALGORITHM = "SHA-256";
    private static final String ABSENT = "\u0000";

    public static PreparationTurn of(long clientId, PreparePaymentRequest request, String turnId) {
        List<String> fields = Arrays.asList(
                Long.toString(clientId),
                request.chatId(),
                Objects.toString(request.basedOnDocumentId(), null),
                request.counterpartyId(),
                request.counterpartyAccountChoice(),
                request.amount() == null ? null : request.amount().amount().stripTrailingZeros().toPlainString(),
                request.purpose() == null ? null : request.purpose().strip(),
                request.payerAccount(),
                request.currency());
        MessageDigest digest = sha256();
        for (String field : fields) {
            byte[] bytes = (field == null ? ABSENT : field).getBytes(StandardCharsets.UTF_8);
            // The length prefix keeps "ab" + "c" and "a" + "bc" apart.
            digest.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
            digest.update(bytes);
        }
        return new PreparationTurn(turnId, HexFormat.of().formatHex(digest.digest()));
    }

    /**
     * Id of the intent this request prepares in this turn. A retry gets the same id, and since the id is the
     * idempotency key of the bank draft, a retry racing the original call still creates one document only.
     */
    public UUID intentId(long clientId) {
        String name = clientId + "/" + turnId + "/" + requestFingerprint;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Every Java runtime provides " + ALGORITHM, impossible);
        }
    }
}
