package by.bankagent.agent.tool;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Amounts as the user wrote them. A model may drop the minus of "-500", and a payment for 500 would then
 * be shown as the amount from the user's request; the sign is checked here against the user's own words.
 */
final class StatedAmounts {

    /**
     * A number with an optional minus before it: a hyphen, a minus or a dash, or the word «минус». A hyphen
     * right after a letter or a digit joins words or dates ("А-45", "2026-12-01") and is not a sign.
     * Thousands may be grouped with spaces ("5 000"); the fraction separator is a dot or a comma.
     */
    private static final Pattern NUMBER = Pattern.compile(
            "(?<minus>(?<![\\p{L}\\d])(?:[-\\u2212\\u2013]|минус)\\s*)?"
                    + "(?<![\\d.,])(?<integer>\\d{1,3}(?:[ \\u00A0]\\d{3})+|\\d+)(?:[.,](?<fraction>\\d+))?(?!\\d)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private StatedAmounts() {
    }

    /**
     * Whether the user wrote this positive amount only with a minus sign in any of the messages. The same
     * number written without a sign, for example in a correction, makes the amount the user's own.
     */
    static boolean negatedByUser(BigDecimal amount, List<String> userTexts) {
        if (amount.signum() <= 0) {
            return false;
        }
        boolean negated = false;
        for (String text : userTexts) {
            Matcher number = NUMBER.matcher(text);
            while (number.find()) {
                if (value(number).compareTo(amount) == 0) {
                    if (number.group("minus") == null) {
                        return false;
                    }
                    negated = true;
                }
            }
        }
        return negated;
    }

    private static BigDecimal value(Matcher number) {
        String integer = number.group("integer").replaceAll("[ \\u00A0]", "");
        String fraction = number.group("fraction");
        return new BigDecimal(fraction == null ? integer : integer + "." + fraction);
    }
}
