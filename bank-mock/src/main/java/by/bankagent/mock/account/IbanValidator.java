package by.bankagent.mock.account;

import by.bankagent.mock.common.BankMockProperties;
import org.springframework.stereotype.Component;

@Component
public class IbanValidator {

    private final boolean verifyChecksum;

    public IbanValidator(BankMockProperties properties) {
        this.verifyChecksum = properties.iban().verifyChecksum();
    }

    public boolean isValid(String value) {
        return Iban.hasBelarusianFormat(value) && (!verifyChecksum || Iban.hasValidChecksum(value));
    }
}
