package by.bankagent.agent.turn;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Codes of confirmation the user typed into the chat. The model is told to ignore them, but it may still
 * quote one: the reply hides them, so a code never travels further in the chat or the audit journal.
 */
final class OneTimeCodes {

    private static final Pattern CODE_IN_REQUEST = Pattern.compile(
            "(?iu)(?:код|пароль|otp|смс|sms)\\D{0,20}?(?<!\\d)(\\d{4,8})(?!\\d)");
    private static final int CODE_GROUP = 1;
    /** The code as a number of its own, not a part of a longer number or of an amount like {@code 1234.00}. */
    private static final String STANDALONE_PREFIX = "(?<![\\d.,])";
    private static final String STANDALONE_SUFFIX = "(?!\\d|[.,]\\d)";

    private OneTimeCodes() {
    }

    static String hidden(String reply, String userText, String placeholder) {
        String result = reply;
        for (String code : codesIn(userText)) {
            result = Pattern.compile(STANDALONE_PREFIX + code + STANDALONE_SUFFIX).matcher(result)
                    .replaceAll(Matcher.quoteReplacement(placeholder));
        }
        return result;
    }

    private static List<String> codesIn(String userText) {
        return CODE_IN_REQUEST.matcher(userText).results().map(match -> match.group(CODE_GROUP)).distinct().toList();
    }
}
