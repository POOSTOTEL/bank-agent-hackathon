package by.bankagent.agent.tool;

import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.llm.ToolDefinition;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Definitions of the tools sent to the model with every step: the name and the argument schema come
 * from {@code contracts}, the descriptions from {@code tool-descriptions.properties}.
 */
@Component
public class ToolCatalog {

    private static final String DESCRIPTIONS = "tool-descriptions.properties";
    private static final String DESCRIPTION_KEY = "%s.description";
    private static final String PARAMETER_KEY = "%s.parameter.%s";

    private final Map<AgentTool, ToolDefinition> definitions = new EnumMap<>(AgentTool.class);

    public ToolCatalog() {
        Properties descriptions = load();
        for (AgentTool tool : AgentTool.values()) {
            definitions.put(tool, definition(tool, descriptions));
        }
    }

    public List<ToolDefinition> definitions() {
        return Arrays.stream(AgentTool.values()).map(definitions::get).toList();
    }

    /** JSON Schema of the tool's arguments. */
    Map<String, Object> schema(AgentTool tool) {
        return definitions.get(tool).parameters();
    }

    @SuppressWarnings("unchecked")
    private static ToolDefinition definition(AgentTool tool, Properties descriptions) {
        Map<String, Object> schema = ToolSchemas.of(tool.parametersType());
        Map<String, Object> properties = (Map<String, Object>) schema.get(ToolSchemas.PROPERTIES);
        properties.replaceAll((name, propertySchema) -> {
            Map<String, Object> described = new LinkedHashMap<>((Map<String, Object>) propertySchema);
            described.put(ToolSchemas.DESCRIPTION, required(descriptions, PARAMETER_KEY.formatted(tool.toolName(), name)));
            return described;
        });
        return new ToolDefinition(tool.toolName(), required(descriptions, DESCRIPTION_KEY.formatted(tool.toolName())), schema);
    }

    private static String required(Properties descriptions, String key) {
        String text = descriptions.getProperty(key);
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("No description for the model: add the key " + key + " to " + DESCRIPTIONS);
        }
        return text;
    }

    private static Properties load() {
        Properties descriptions = new Properties();
        try (Reader reader = new InputStreamReader(
                new ClassPathResource(DESCRIPTIONS).getInputStream(), StandardCharsets.UTF_8)) {
            descriptions.load(reader);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + DESCRIPTIONS, failure);
        }
        return descriptions;
    }
}
