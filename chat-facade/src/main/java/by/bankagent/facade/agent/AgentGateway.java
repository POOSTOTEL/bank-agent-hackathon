package by.bankagent.facade.agent;

import java.util.function.Supplier;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/**
 * Calls of the agent that produce a chat message. Whatever goes wrong, the caller gets an
 * {@link ApiException}: an answer that cannot be read is the same to the user as no answer.
 */
@Component
public class AgentGateway {

    private final AgentProcessorClient agent;

    public AgentGateway(AgentProcessorClient agent) {
        this.agent = agent;
    }

    public AgentReply runTurn(TurnRequest request) {
        return readable(() -> agent.runTurn(request));
    }

    public AgentReply reportEvent(DialogEventRequest request) {
        return readable(() -> agent.reportEvent(request));
    }

    private static AgentReply readable(Supplier<AgentReply> call) {
        AgentReply reply;
        try {
            reply = call.get();
        } catch (RestClientException unreadable) {
            throw new ApiException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, unreadable);
        }
        if (reply == null) {
            throw new ApiException(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        return reply;
    }
}
