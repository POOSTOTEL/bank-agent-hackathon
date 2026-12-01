package by.bankagent.agent.tool;

import by.bankagent.contracts.common.Money;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Builds the JSON Schema of a tool's arguments from its parameter record. Only the keywords
 * {@link SchemaValidator} understands are produced. A nullable component is left out of {@code required};
 * its type stays plain because several OpenAI-compatible providers reject type unions.
 */
final class ToolSchemas {

    static final String TYPE = "type";
    static final String PROPERTIES = "properties";
    static final String REQUIRED = "required";
    static final String ADDITIONAL_PROPERTIES = "additionalProperties";
    static final String ITEMS = "items";
    static final String ENUM = "enum";
    static final String PATTERN = "pattern";
    static final String FORMAT = "format";
    static final String MIN_LENGTH = "minLength";
    static final String MINIMUM = "minimum";
    static final String MAXIMUM = "maximum";
    static final String DESCRIPTION = "description";

    static final String TYPE_OBJECT = "object";
    static final String TYPE_ARRAY = "array";
    static final String TYPE_STRING = "string";
    static final String TYPE_INTEGER = "integer";
    static final String TYPE_BOOLEAN = "boolean";
    static final String FORMAT_DATE = "date";

    private ToolSchemas() {
    }

    static Map<String, Object> of(Class<? extends Record> parametersType) {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (RecordComponent component : parametersType.getRecordComponents()) {
            properties.put(component.getName(), componentSchema(component));
            if (!component.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
                required.add(component.getName());
            }
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put(TYPE, TYPE_OBJECT);
        schema.put(PROPERTIES, properties);
        if (!required.isEmpty()) {
            schema.put(REQUIRED, List.copyOf(required));
        }
        schema.put(ADDITIONAL_PROPERTIES, false);
        return schema;
    }

    private static Map<String, Object> componentSchema(RecordComponent component) {
        Map<String, Object> schema = typeSchema(component.getGenericType(), component.getAnnotatedType());
        constraint(component, NotBlank.class).ifPresent(notBlank -> schema.put(MIN_LENGTH, 1));
        constraint(component, Min.class).ifPresent(min -> schema.put(MINIMUM, min.value()));
        constraint(component, Max.class).ifPresent(max -> schema.put(MAXIMUM, max.value()));
        constraint(component, Positive.class).ifPresent(positive -> schema.put(MINIMUM, 1L));
        return schema;
    }

    private static Map<String, Object> typeSchema(Type type, AnnotatedType annotatedType) {
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() == List.class) {
            AnnotatedType element = ((AnnotatedParameterizedType) annotatedType).getAnnotatedActualTypeArguments()[0];
            return schemaOf(TYPE_ARRAY, ITEMS, typeSchema(element.getType(), element));
        }
        Class<?> raw = (Class<?>) type;
        if (raw == String.class) {
            return schemaOf(TYPE_STRING);
        }
        if (raw == Integer.class || raw == Long.class || raw == int.class || raw == long.class) {
            return schemaOf(TYPE_INTEGER);
        }
        if (raw == Boolean.class || raw == boolean.class) {
            return schemaOf(TYPE_BOOLEAN);
        }
        if (raw == Money.class) {
            return schemaOf(TYPE_STRING, PATTERN, "^" + Money.PATTERN + "$");
        }
        if (raw == LocalDate.class) {
            return schemaOf(TYPE_STRING, FORMAT, FORMAT_DATE);
        }
        if (raw.isEnum()) {
            List<String> names = Arrays.stream(raw.getEnumConstants()).map(constant -> ((Enum<?>) constant).name()).toList();
            return schemaOf(TYPE_STRING, ENUM, names);
        }
        if (raw.isRecord()) {
            return of(raw.asSubclass(Record.class));
        }
        throw new IllegalArgumentException("No JSON Schema mapping for tool parameter type " + raw.getName());
    }

    /** Bean Validation annotations are not allowed on record components themselves; they end up on the accessor. */
    private static <A extends Annotation> Optional<A> constraint(RecordComponent component, Class<A> type) {
        A onAccessor = component.getAccessor().getAnnotation(type);
        return Optional.ofNullable(onAccessor != null ? onAccessor : component.getAnnotatedType().getAnnotation(type));
    }

    private static Map<String, Object> schemaOf(String type) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put(TYPE, type);
        return schema;
    }

    private static Map<String, Object> schemaOf(String type, String keyword, Object value) {
        Map<String, Object> schema = schemaOf(type);
        schema.put(keyword, value);
        return schema;
    }
}
