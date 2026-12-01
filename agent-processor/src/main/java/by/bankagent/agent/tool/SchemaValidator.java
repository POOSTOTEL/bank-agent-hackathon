package by.bankagent.agent.tool;

import by.bankagent.contracts.common.FieldViolation;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Checks tool arguments against a schema built by {@link ToolSchemas}. A null value of an optional
 * property is read as an absent one: models often send explicit nulls.
 */
final class SchemaValidator {

    private static final String ROOT = "arguments";

    private SchemaValidator() {
    }

    /** Empty when the arguments fit the schema. */
    static List<FieldViolation> validate(Map<String, Object> arguments, Map<String, Object> schema) {
        List<FieldViolation> violations = new ArrayList<>();
        checkObject(arguments, schema, "", violations);
        return List.copyOf(violations);
    }

    private static void check(Object value, Map<String, Object> schema, String path, List<FieldViolation> violations) {
        switch ((String) schema.get(ToolSchemas.TYPE)) {
            case ToolSchemas.TYPE_OBJECT -> checkObject(value, schema, path, violations);
            case ToolSchemas.TYPE_ARRAY -> checkArray(value, schema, path, violations);
            case ToolSchemas.TYPE_STRING -> checkString(value, schema, path, violations);
            case ToolSchemas.TYPE_INTEGER -> checkInteger(value, schema, path, violations);
            case ToolSchemas.TYPE_BOOLEAN -> {
                if (!(value instanceof Boolean)) {
                    violations.add(violation(path, "must be true or false"));
                }
            }
            default -> throw new IllegalStateException("Unsupported schema type at " + path);
        }
    }

    @SuppressWarnings("unchecked")
    private static void checkObject(Object value, Map<String, Object> schema, String path, List<FieldViolation> violations) {
        if (!(value instanceof Map<?, ?> object)) {
            violations.add(violation(path, "must be an object"));
            return;
        }
        Map<String, Object> properties = (Map<String, Object>) schema.get(ToolSchemas.PROPERTIES);
        List<String> required = (List<String>) schema.getOrDefault(ToolSchemas.REQUIRED, List.of());
        for (String name : required) {
            if (object.get(name) == null) {
                violations.add(violation(child(path, name), "is required"));
            }
        }
        object.forEach((name, propertyValue) -> {
            String propertyPath = child(path, String.valueOf(name));
            Object propertySchema = properties.get(name);
            if (propertySchema == null) {
                violations.add(violation(propertyPath, "is not a parameter of this tool"));
            } else if (propertyValue != null) {
                check(propertyValue, (Map<String, Object>) propertySchema, propertyPath, violations);
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void checkArray(Object value, Map<String, Object> schema, String path, List<FieldViolation> violations) {
        if (!(value instanceof List<?> items)) {
            violations.add(violation(path, "must be an array"));
            return;
        }
        Map<String, Object> itemSchema = (Map<String, Object>) schema.get(ToolSchemas.ITEMS);
        for (int index = 0; index < items.size(); index++) {
            String itemPath = path + "[" + index + "]";
            Object item = items.get(index);
            if (item == null) {
                violations.add(violation(itemPath, "must not be null"));
            } else {
                check(item, itemSchema, itemPath, violations);
            }
        }
    }

    private static void checkString(Object value, Map<String, Object> schema, String path, List<FieldViolation> violations) {
        if (!(value instanceof String text)) {
            violations.add(violation(path, schema.containsKey(ToolSchemas.PATTERN)
                    ? "must be a decimal string in quotes, for example \"1250.00\""
                    : "must be a string"));
            return;
        }
        Object minLength = schema.get(ToolSchemas.MIN_LENGTH);
        if (minLength != null && text.isBlank()) {
            violations.add(violation(path, "must not be blank"));
        }
        Object pattern = schema.get(ToolSchemas.PATTERN);
        if (pattern != null && !Pattern.compile((String) pattern).matcher(text).matches()) {
            violations.add(violation(path, "must be a decimal string, for example \"1250.00\""));
        }
        Object allowed = schema.get(ToolSchemas.ENUM);
        if (allowed != null && !((List<?>) allowed).contains(text)) {
            violations.add(violation(path, "must be one of " + allowed));
        }
        if (ToolSchemas.FORMAT_DATE.equals(schema.get(ToolSchemas.FORMAT)) && !isIsoDate(text)) {
            violations.add(violation(path, "must be a date in the form YYYY-MM-DD"));
        }
    }

    private static void checkInteger(Object value, Map<String, Object> schema, String path, List<FieldViolation> violations) {
        Long number = integerValue(value);
        if (number == null) {
            violations.add(violation(path, "must be an integer"));
            return;
        }
        Object minimum = schema.get(ToolSchemas.MINIMUM);
        if (minimum != null && number < (Long) minimum) {
            violations.add(violation(path, "must be at least " + minimum));
        }
        Object maximum = schema.get(ToolSchemas.MAXIMUM);
        if (maximum != null && number > (Long) maximum) {
            violations.add(violation(path, "must be at most " + maximum));
        }
    }

    private static @Nullable Long integerValue(Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof Short) {
            return ((Number) value).longValue();
        }
        if (value instanceof BigInteger big && big.bitLength() < Long.SIZE) {
            return big.longValue();
        }
        return null;
    }

    private static boolean isIsoDate(String text) {
        try {
            LocalDate.parse(text);
            return true;
        } catch (DateTimeParseException notDate) {
            return false;
        }
    }

    private static String child(String path, String name) {
        return path.isEmpty() ? name : path + "." + name;
    }

    private static FieldViolation violation(String path, String message) {
        return new FieldViolation(path.isEmpty() ? ROOT : path, message);
    }
}
