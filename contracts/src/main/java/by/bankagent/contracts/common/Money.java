package by.bankagent.contracts.common;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Monetary amount. In JSON it is a decimal string ("1250.00"), never a number, so no value passes through double.
 * The amount is kept in canonical form: at least two fraction digits and no further trailing zeros,
 * which makes "1250", "1250.0" and "1250.000" equal. Sign and precision are not restricted here:
 * rejecting a negative or over-precise amount is a business rule of the service that receives it.
 */
public record Money(BigDecimal amount) {

    /** Accepted JSON form; also the pattern to put into the JSON Schema of tool parameters. */
    public static final String PATTERN = "-?\\d+(\\.\\d+)?";

    private static final Pattern FORMAT = Pattern.compile(PATTERN);
    private static final int MINOR_UNIT_DIGITS = 2;

    public Money {
        Objects.requireNonNull(amount, "amount");
        BigDecimal stripped = amount.stripTrailingZeros();
        amount = stripped.scale() < MINOR_UNIT_DIGITS ? stripped.setScale(MINOR_UNIT_DIGITS) : stripped;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static Money parse(String text) {
        Objects.requireNonNull(text, "text");
        String trimmed = text.trim();
        if (!FORMAT.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Amount must be a decimal string like 1250.00, got: " + text);
        }
        return new Money(new BigDecimal(trimmed));
    }

    @JsonValue
    @Override
    public String toString() {
        return amount.toPlainString();
    }
}
