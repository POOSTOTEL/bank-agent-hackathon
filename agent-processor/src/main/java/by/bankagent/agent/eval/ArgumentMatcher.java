package by.bankagent.agent.eval;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Compares the arguments a model produced with the expectation of a reference scenario, in the notation
 * of {@code scenarios.yaml}: a plain value means equality (strings ignore case and outer spaces, amounts
 * compare as numbers), {@code {contains: x}} a substring, {@code {anyOf: [...]}} any of the values, a
 * list is compared element by element, an object by the keys the scenario lists.
 */
final class ArgumentMatcher {

    private static final String CONTAINS = "contains";
    private static final String ANY_OF = "anyOf";

    private final RelativeDates dates;

    ArgumentMatcher(RelativeDates dates) {
        this.dates = dates;
    }

    boolean matches(@Nullable Object expected, @Nullable Object actual) {
        if (expected instanceof Map<?, ?> object) {
            return matchesObject(object, actual);
        }
        if (expected instanceof List<?> items) {
            return matchesList(items, actual);
        }
        if (expected == null || actual == null) {
            return expected == actual;
        }
        return matchesScalar(expected, actual);
    }

    private boolean matchesObject(Map<?, ?> expected, @Nullable Object actual) {
        if (expected.size() == 1 && expected.containsKey(CONTAINS)) {
            return actual instanceof String text && normalized(text).contains(normalized(String.valueOf(expected.get(CONTAINS))));
        }
        if (expected.size() == 1 && expected.containsKey(ANY_OF)) {
            return ((List<?>) expected.get(ANY_OF)).stream().anyMatch(option -> matches(option, actual));
        }
        if (!(actual instanceof Map<?, ?> actualObject)) {
            return false;
        }
        return expected.entrySet().stream()
                .allMatch(member -> matches(member.getValue(), actualObject.get(member.getKey())));
    }

    private boolean matchesList(List<?> expected, @Nullable Object actual) {
        if (!(actual instanceof List<?> actualItems) || actualItems.size() != expected.size()) {
            return false;
        }
        for (int index = 0; index < expected.size(); index++) {
            if (!matches(expected.get(index), actualItems.get(index))) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesScalar(Object expected, Object actual) {
        String expectedText = dates.resolve(String.valueOf(expected));
        String actualText = String.valueOf(actual);
        Optional<BigDecimal> expectedNumber = number(expectedText);
        Optional<BigDecimal> actualNumber = number(actualText);
        if (expectedNumber.isPresent() && actualNumber.isPresent()) {
            return expectedNumber.get().compareTo(actualNumber.get()) == 0;
        }
        return normalized(expectedText).equals(normalized(actualText));
    }

    private static Optional<BigDecimal> number(String text) {
        try {
            return Optional.of(new BigDecimal(text.trim()));
        } catch (NumberFormatException notNumber) {
            return Optional.empty();
        }
    }

    private static String normalized(String text) {
        return text.trim().toLowerCase(Locale.ROOT);
    }
}
