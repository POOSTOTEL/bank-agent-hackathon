package by.bankagent.bankadapter.client;

import java.util.List;

import by.bankagent.bankadapter.bank.BankClientProfile;
import by.bankagent.bankadapter.bank.BankGateway;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.ClientType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ClientProfileService {

    private static final Logger log = LoggerFactory.getLogger(ClientProfileService.class);

    private static final int LEGAL_ENTITY_ID = 1;
    private static final int SOLE_PROPRIETOR_ID = 2;

    private final BankGateway bank;

    ClientProfileService(BankGateway bank) {
        this.bank = bank;
    }

    public ClientProfile profile(long clientId) {
        BankClientProfile profile = bank.clientProfile(clientId);
        List<String> accounts = profile.accounts() == null ? List.of() : profile.accounts();
        return new ClientProfile(profile.id(), profile.name(), profile.unp(), typeOf(profile), accounts);
    }

    private static @Nullable ClientType typeOf(BankClientProfile profile) {
        Integer legalFormId = profile.type() == null ? null : profile.type().id();
        if (legalFormId == null) {
            return null;
        }
        return switch (legalFormId) {
            case LEGAL_ENTITY_ID -> ClientType.LEGAL_ENTITY;
            case SOLE_PROPRIETOR_ID -> ClientType.SOLE_PROPRIETOR;
            default -> {
                log.warn("Client {} has an unknown legal form id {}", profile.id(), legalFormId);
                yield null;
            }
        };
    }
}
