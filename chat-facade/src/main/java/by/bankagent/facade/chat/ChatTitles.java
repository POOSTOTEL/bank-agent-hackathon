package by.bankagent.facade.chat;

import java.util.regex.Pattern;

import by.bankagent.facade.FacadeTexts;

/** Titles cut from the text of the user. */
public final class ChatTitles {

    static final int MAX_LENGTH = 48;

    private static final String DEFAULT_TITLE_KEY = "chat.default-title";
    private static final String ELLIPSIS = "…";
    private static final char SPACE = ' ';
    private static final FacadeTexts TEXTS = new FacadeTexts();
    /** Belarusian IBAN, optionally written in groups; the account number must not become a title. */
    private static final Pattern IBAN = Pattern.compile(
            "BY\\s?\\d{2}\\s?[A-Z0-9]{4}(?:\\s?[A-Z0-9]{4}){5}", Pattern.CASE_INSENSITIVE);
    /** Card number written in four groups. */
    private static final Pattern CARD_NUMBER = Pattern.compile("\\b\\d{4}(?: \\d{4}){3}\\b");
    /** Long digit runs: account numbers and taxpayer numbers (УНП). */
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d{9,}");

    private ChatTitles() {
    }

    /**
     * The first message with account and taxpayer numbers dropped and spaces collapsed, cut to
     * {@value #MAX_LENGTH} characters at a word boundary; a word longer than that is cut inside.
     * The default title is returned when nothing meaningful is left.
     */
    public static String fromFirstMessage(String text) {
        String withoutIban = IBAN.matcher(text).replaceAll(" ");
        String redacted = LONG_NUMBER.matcher(CARD_NUMBER.matcher(withoutIban).replaceAll(" ")).replaceAll(" ");
        String collapsed = String.join(" ", redacted.trim().split("\\s+"));
        if (collapsed.isEmpty()) {
            return TEXTS.text(DEFAULT_TITLE_KEY);
        }
        if (collapsed.length() <= MAX_LENGTH) {
            return collapsed;
        }
        String head = collapsed.substring(0, MAX_LENGTH);
        boolean cutsWord = collapsed.charAt(MAX_LENGTH) != SPACE;
        if (cutsWord && head.indexOf(SPACE) >= 0) {
            head = head.substring(0, head.lastIndexOf(SPACE));
        }
        return head.stripTrailing() + ELLIPSIS;
    }
}
