package by.bankagent.agent.eval;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves the date placeholders of {@code scenarios.yaml} ({@code ${today}}, {@code ${today-30d}},
 * {@code ${monthStart}}, ...) against today's date in the bank's time zone.
 */
record RelativeDates(LocalDate today) {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{(\\w+)(?:([+-])(\\d+)d)?}");

    /** The ISO date for a placeholder; any other text is returned unchanged. */
    String resolve(String text) {
        Matcher placeholder = PLACEHOLDER.matcher(text.trim());
        if (!placeholder.matches()) {
            return text;
        }
        LocalDate base = switch (placeholder.group(1)) {
            case "today" -> today;
            case "monthStart" -> today.withDayOfMonth(1);
            case "monthEnd" -> today.withDayOfMonth(today.lengthOfMonth());
            case "prevMonthStart" -> today.minusMonths(1).withDayOfMonth(1);
            case "prevMonthEnd" -> today.withDayOfMonth(1).minusDays(1);
            case "yearStart" -> today.withDayOfYear(1);
            default -> null;
        };
        if (base == null) {
            return text;
        }
        if (placeholder.group(2) == null) {
            return base.toString();
        }
        long days = Long.parseLong(placeholder.group(3));
        return ("+".equals(placeholder.group(2)) ? base.plusDays(days) : base.minusDays(days)).toString();
    }
}
