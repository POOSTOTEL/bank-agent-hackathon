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
     * A number with an optional minus before it. A hyphen or an en dash is a sign only when written right
     * before the digits ("-900"); followed by a space it separates words ("Отправь - 900 Альфе"). The
     * mathematical minus and the word «минус» are signs with or without a space. A hyphen right after a
     * letter or a digit joins words, dates or ranges ("А-45", "2026-12-01", "1000-100") and is not a sign.
     * Thousands may be grouped with spaces ("5 000"); the fraction separator is a dot or a comma.
     */
    private static final Pattern NUMBER = Pattern.compile(
            "(?<minus>(?<![\\p{L}\\d])(?:[-\\u2013]|\\u2212\\s*|минус\\s*))?"
                    + "(?<![\\d.,])(?<integer>\\d{1,3}(?:[ \\u00A0]\\d{3})+|\\d+)(?:[.,](?<fraction>\\d+))?(?!\\d)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * A whole message that only confirms what the assistant proposed, such as the positive reading of an
     * amount written with a minus: «Подтверждаю», «Да, верно».
     */
    private static final Pattern CONFIRMATION = Pattern.compile(
            "\\s*(?:да|ок|окей|верно|согласен|согласна|подтверждаю)(?:[\\s,]+(?:да|верно|всё верно|все верно|подтверждаю))*[\\s.!]*",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private StatedAmounts() {
    }

    /**
     * Whether the user wrote this positive amount only with a minus sign in any of the messages. The same
     * number written without a sign, for example in a correction, makes the amount the user's own; so does
     * a later message that only confirms, the answer to the assistant asking whether the amount is positive.
     */
    static boolean negatedByUser(BigDecimal amount, List<String> userTexts) {
        if (amount.signum() <= 0) {
            return false;
        }
        boolean negated = false;
        for (String text : userTexts) {
            if (negated && CONFIRMATION.matcher(text).matches()) {
                negated = false;
                continue;
            }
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
