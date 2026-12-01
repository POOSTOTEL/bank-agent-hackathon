package by.bankagent.mock.account;

import java.math.BigInteger;
import java.util.regex.Pattern;

public final class Iban {

    private static final Pattern BELARUSIAN = Pattern.compile("BY\\d{2}[A-Z0-9]{4}\\d{4}[A-Z0-9]{16}");
    private static final BigInteger MODULUS = BigInteger.valueOf(97);

    private Iban() {
    }

    public static boolean hasBelarusianFormat(String value) {
        return BELARUSIAN.matcher(value).matches();
    }

    /** ISO 13616 mod-97 check; the value must already have a valid format. */
    public static boolean hasValidChecksum(String iban) {
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder();
        rearranged.chars().forEach(symbol -> digits.append(Character.getNumericValue(symbol)));
        return new BigInteger(digits.toString()).mod(MODULUS).intValue() == 1;
    }
}
