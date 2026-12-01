package by.bankagent.agent.turn;

import by.bankagent.agent.client.BankAdapterClient;
import by.bankagent.agent.dialog.DialogState;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.platform.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Supplies the client's name for the model's context: read from the bank once per dialog, then kept in its state. */
@Component
class ClientNames {

    private static final Logger log = LoggerFactory.getLogger(ClientNames.class);

    private final BankAdapterClient bankAdapter;
    private final AgentMessages messages;

    ClientNames(BankAdapterClient bankAdapter, AgentMessages messages) {
        this.bankAdapter = bankAdapter;
        this.messages = messages;
    }

    /** The state with the client's name filled in; unchanged when the bank cannot be asked right now. */
    DialogState named(DialogState state, long clientId) {
        if (state.clientName() != null) {
            return state;
        }
        try {
            return state.withClientName(bankAdapter.profile(clientId).name());
        } catch (ApiException failure) {
            log.warn("Client name was not read ({}), the model gets a placeholder", failure.errorCode().code());
            return state;
        }
    }

    /** The name to tell the model; a neutral placeholder when the bank has not given one. */
    String nameFor(DialogState state, long clientId) {
        return state.clientName() != null ? state.clientName() : messages.text("client.unnamed", String.valueOf(clientId));
    }
}
