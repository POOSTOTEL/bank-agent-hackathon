package by.bankagent.contracts.bankadapter;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * @param type     null when the bank returned no legal form for the client
 * @param accounts IBANs of the client; empty when the client has no accounts
 */
public record ClientProfile(long clientId, String name, String unp, @Nullable ClientType type, List<String> accounts) {

    public ClientProfile {
        accounts = List.copyOf(accounts);
    }
}
