package by.bankagent.payment.intent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.payment.PaymentRequisites;

/**
 * Fingerprint of the requisites the user confirms. The UI sends it back with the OTP, so a
 * confirmation always refers to exactly the requisites that were shown.
 */
public final class RequisitesHash {

    private static final String ALGORITHM = "SHA-256";

    private RequisitesHash() {
    }

    public static String of(PaymentRequisites requisites) {
        PaymentRecipient recipient = requisites.recipient();
        List<String> fields = List.of(
                requisites.amount().toString(),
                requisites.currency(),
                requisites.purpose(),
                requisites.payerAccount(),
                recipient.name(),
                recipient.unp(),
                recipient.account(),
                recipient.bankName(),
                recipient.bankBic());
        MessageDigest digest = sha256();
        for (String field : fields) {
            byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
            // The length prefix keeps "ab" + "c" and "a" + "bc" apart.
            digest.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
            digest.update(bytes);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("Every Java runtime provides " + ALGORITHM, impossible);
        }
    }
}
