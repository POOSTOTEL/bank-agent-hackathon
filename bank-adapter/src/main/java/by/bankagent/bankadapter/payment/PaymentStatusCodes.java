package by.bankagent.bankadapter.payment;

import java.util.Map;
import java.util.Optional;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import org.springframework.stereotype.Component;

/** Numeric status codes of the bank and the statuses they stand for. */
@Component
class PaymentStatusCodes {

    private final Map<PaymentStatus, Integer> bankIds;

    PaymentStatusCodes(BankAdapterProperties properties) {
        this.bankIds = Map.copyOf(properties.statusIds());
    }

    /** @return {@link PaymentStatus#UNKNOWN} for a code the settings do not list */
    PaymentStatus statusOf(int bankId) {
        return bankIds.entrySet().stream()
                .filter(entry -> entry.getValue() == bankId)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(PaymentStatus.UNKNOWN);
    }

    /** @return empty when the bank has no code for the status, as for {@link PaymentStatus#UNKNOWN} */
    Optional<Integer> bankIdOf(PaymentStatus status) {
        return Optional.ofNullable(bankIds.get(status));
    }
}
