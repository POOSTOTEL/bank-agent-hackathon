package by.bankagent.facade.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Checks a JSON document against a schema of {@code contracts/openapi/facade.yaml}. Covers the keywords
 * that file uses. Stricter than JSON Schema in one respect: a property the schema does not declare is a
 * violation unless the schema says {@code additionalProperties}, so that an undocumented field is noticed.
 */
public final class OpenApiSchema {

    private static final String SCHEMA_REFERENCE_PREFIX = "#/components/schemas/";

    private final JsonNode schemas;

    private OpenApiSchema(JsonNode schemas) {
        this.schemas = schemas;
    }

    public static OpenApiSchema facade() {
        try (InputStream specification = OpenApiSchema.class.getResourceAsStream("/openapi/facade.yaml")) {
            return new OpenApiSchema(new YAMLMapper().readTree(specification).get("components").get("schemas"));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    /** Violations of the named schema by the document; empty when it conforms. */
    public List<String> violations(String schemaName, JsonNode document) {
        JsonNode schema = schemas.get(schemaName);
        if (schema == null) {
            throw new IllegalArgumentException("No schema " + schemaName + " in facade.yaml");
        }
        List<String> violations = new ArrayList<>();
        check(schema, document, "$", violations);
        return violations;
    }

    private void check(JsonNode schema, JsonNode value, String path, List<String> violations) {
        if (schema.has("$ref")) {
            String reference = schema.get("$ref").asString();
            check(schemas.get(reference.substring(SCHEMA_REFERENCE_PREFIX.length())), value, path, violations);
            return;
        }
        if (schema.has("oneOf")) {
            checkOneOf(schema.get("oneOf"), value, path, violations);
            return;
        }
        if (schema.has("type") && !hasAllowedType(schema.get("type"), value)) {
            violations.add(path + ": expected type " + schema.get("type") + ", got " + value);
            return;
        }
        if (schema.has("enum") && !contains(schema.get("enum"), value)) {
            violations.add(path + ": " + value + " is not one of " + schema.get("enum"));
        }
        if (value.isObject()) {
            checkObject(schema, value, path, violations);
        } else if (value.isArray()) {
            checkArray(schema, value, path, violations);
        } else if (value.isString()) {
            checkString(schema, value.asString(), path, violations);
        } else if (value.isNumber()) {
            checkNumber(schema, value, path, violations);
        }
    }

    private void checkOneOf(JsonNode alternatives, JsonNode value, String path, List<String> violations) {
        long matching = 0;
        for (JsonNode alternative : alternatives) {
            List<String> ofAlternative = new ArrayList<>();
            check(alternative, value, path, ofAlternative);
            if (ofAlternative.isEmpty()) {
                matching++;
            }
        }
        if (matching != 1) {
            violations.add(path + ": matches " + matching + " alternatives of oneOf, expected exactly one: " + value);
        }
    }

    private void checkObject(JsonNode schema, JsonNode value, String path, List<String> violations) {
        JsonNode properties = schema.get("properties");
        if (schema.has("required")) {
            for (JsonNode required : schema.get("required")) {
                if (!value.has(required.asString())) {
                    violations.add(path + ": required property " + required.asString() + " is missing");
                }
            }
        }
        boolean openForExtension = schema.has("additionalProperties") || properties == null;
        for (String name : value.propertyNames()) {
            JsonNode propertySchema = properties == null ? null : properties.get(name);
            if (propertySchema != null) {
                check(propertySchema, value.get(name), path + "." + name, violations);
            } else if (!openForExtension) {
                violations.add(path + ": property " + name + " is not declared in the schema");
            }
        }
    }

    private void checkArray(JsonNode schema, JsonNode value, String path, List<String> violations) {
        if (schema.has("minItems") && value.size() < schema.get("minItems").asInt()) {
            violations.add(path + ": fewer than " + schema.get("minItems") + " items");
        }
        if (schema.has("items")) {
            for (int index = 0; index < value.size(); index++) {
                check(schema.get("items"), value.get(index), path + "[" + index + "]", violations);
            }
        }
    }

    private static void checkString(JsonNode schema, String value, String path, List<String> violations) {
        if (schema.has("pattern") && !Pattern.compile(schema.get("pattern").asString()).matcher(value).find()) {
            violations.add(path + ": '" + value + "' does not match " + schema.get("pattern"));
        }
        if (schema.has("minLength") && value.length() < schema.get("minLength").asInt()) {
            violations.add(path + ": shorter than " + schema.get("minLength"));
        }
        if (schema.has("maxLength") && value.length() > schema.get("maxLength").asInt()) {
            violations.add(path + ": longer than " + schema.get("maxLength"));
        }
        if (schema.has("format") && !hasFormat(schema.get("format").asString(), value)) {
            violations.add(path + ": '" + value + "' is not a " + schema.get("format").asString());
        }
    }

    private static void checkNumber(JsonNode schema, JsonNode value, String path, List<String> violations) {
        if (schema.has("minimum") && value.asDouble() < schema.get("minimum").asDouble()) {
            violations.add(path + ": less than " + schema.get("minimum"));
        }
        if (schema.has("maximum") && value.asDouble() > schema.get("maximum").asDouble()) {
            violations.add(path + ": greater than " + schema.get("maximum"));
        }
    }

    private static boolean hasFormat(String format, String value) {
        try {
            switch (format) {
                case "date-time" -> Instant.parse(value);
                case "date" -> LocalDate.parse(value);
                default -> {
                }
            }
            return true;
        } catch (DateTimeParseException wrongFormat) {
            return false;
        }
    }

    private static boolean hasAllowedType(JsonNode type, JsonNode value) {
        if (type.isArray()) {
            for (JsonNode alternative : type) {
                if (hasType(alternative.asString(), value)) {
                    return true;
                }
            }
            return false;
        }
        return hasType(type.asString(), value);
    }

    private static boolean hasType(String type, JsonNode value) {
        return switch (type) {
            case "string" -> value.isString();
            case "integer" -> value.isIntegralNumber();
            case "number" -> value.isNumber();
            case "boolean" -> value.isBoolean();
            case "object" -> value.isObject();
            case "array" -> value.isArray();
            case "null" -> value.isNull();
            default -> throw new IllegalArgumentException("Unsupported schema type " + type);
        };
    }

    private static boolean contains(JsonNode allowed, JsonNode value) {
        for (JsonNode candidate : allowed) {
            if (candidate.equals(value)) {
                return true;
            }
        }
        return false;
    }
}
