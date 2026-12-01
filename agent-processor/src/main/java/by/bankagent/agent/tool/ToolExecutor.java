package by.bankagent.agent.tool;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.contracts.llm.ToolCall;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs a tool call of the model: finds the tool, refuses a repeated call, checks the arguments against
 * the schema and turns every failure into an error result the model can explain to the user.
 */
@Component
public class ToolExecutor {

    private final Map<AgentTool, ToolHandler<?>> handlers = new EnumMap<>(AgentTool.class);
    private final ToolCatalog catalog;
    private final JsonMapper json;
    private final ErrorMessages errorMessages;
    private final AgentMessages messages;
    private final AuditPublisher audit;

    ToolExecutor(
            List<ToolHandler<?>> handlers,
            ToolCatalog catalog,
            JsonMapper json,
            ErrorMessages errorMessages,
            AgentMessages messages,
            AuditPublisher audit) {
        handlers.forEach(handler -> this.handlers.put(handler.tool(), handler));
        if (this.handlers.size() != AgentTool.values().length) {
            throw new IllegalStateException("Every tool of the contract needs exactly one handler, got " + this.handlers.keySet());
        }
        this.catalog = catalog;
        this.json = json;
        this.errorMessages = errorMessages;
        this.messages = messages;
        this.audit = audit;
    }

    /**
     * @param callsOfTurn signatures of the calls already made in this turn; the signature of this call is added
     */
    public ToolOutcome execute(ToolCall call, ToolCallContext context, Set<String> callsOfTurn) {
        Optional<AgentTool> tool = AgentTool.byToolName(call.name());
        if (tool.isEmpty()) {
            return rejected(ToolFailureCode.UNKNOWN_TOOL, Map.of(), call.name());
        }
        if (!callsOfTurn.add(signature(call))) {
            return rejected(ToolFailureCode.DUPLICATE_TOOL_CALL, Map.of(), call.name());
        }
        List<FieldViolation> violations = SchemaValidator.validate(call.arguments(), catalog.schema(tool.get()));
        if (!violations.isEmpty()) {
            return invalidArguments(violations);
        }
        return run(handlers.get(tool.get()), call, context);
    }

    private <P extends Record> ToolOutcome run(ToolHandler<P> handler, ToolCall call, ToolCallContext context) {
        P parameters = parameters(handler, call);
        if (parameters == null) {
            return invalidArguments(List.of());
        }
        try {
            return handler.execute(parameters, context);
        } catch (ApiException failure) {
            return failure(failure, call.name());
        }
    }

    /** The schema cannot express every rule of a type (a date like 2026-02-30), so conversion may still fail. */
    @SuppressWarnings("unchecked")
    private <P extends Record> @Nullable P parameters(ToolHandler<P> handler, ToolCall call) {
        try {
            return (P) json.convertValue(call.arguments(), handler.tool().parametersType());
        } catch (JacksonException | IllegalArgumentException unreadable) {
            return null;
        }
    }

    /** A failed dependency goes to the audit journal; a refusal of the tool itself is not an incident. */
    private ToolOutcome failure(ApiException failure, String toolName) {
        ErrorCode code = failure.errorCode();
        String message = errorMessages.detail(failure, messages.locale());
        if (!(code instanceof ToolFailureCode)) {
            audit.publish(AuditEventType.ERROR,
                    new ErrorPayload(code.code(), message, code.httpStatus(), code.retryable(), toolName));
        }
        return ToolOutcome.failed(new ToolError(code.code(), message, code.retryable(), failure.properties()));
    }

    private ToolOutcome invalidArguments(List<FieldViolation> violations) {
        return rejected(ToolFailureCode.TOOL_ARGUMENTS_INVALID, Map.of(ProblemProperties.VIOLATIONS, violations));
    }

    private ToolOutcome rejected(ToolFailureCode code, Map<String, Object> details, Object... messageArguments) {
        String message = errorMessages.text(code, messages.locale(), messageArguments);
        return ToolOutcome.failed(new ToolError(code.code(), message, code.retryable(), details));
    }

    /** Null arguments are dropped and keys sorted, so that {@code {"a": null}} and {@code {}} are the same call. */
    private String signature(ToolCall call) {
        return call.name() + json.writeValueAsString(canonical(call.arguments()));
    }

    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> object) {
            Map<String, Object> sorted = new TreeMap<>();
            object.forEach((name, member) -> {
                if (member != null) {
                    sorted.put(String.valueOf(name), canonical(member));
                }
            });
            return sorted;
        }
        if (value instanceof List<?> items) {
            return items.stream().map(ToolExecutor::canonical).toList();
        }
        return value;
    }
}
