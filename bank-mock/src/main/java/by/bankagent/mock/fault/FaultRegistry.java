package by.bankagent.mock.fault;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import by.bankagent.mock.common.BankOperation;
import by.bankagent.mock.common.Resettable;
import org.springframework.stereotype.Component;

@Component
class FaultRegistry implements Resettable {

    private final Map<BankOperation, Fault> faults = new EnumMap<>(BankOperation.class);

    synchronized void put(BankOperation operation, Fault fault) {
        faults.put(operation, fault);
    }

    synchronized void remove(BankOperation operation) {
        faults.remove(operation);
    }

    synchronized Map<BankOperation, Fault> active() {
        return new EnumMap<>(faults);
    }

    /** Returns the fault to apply to the current call and counts the call against the fault's limit. */
    synchronized Optional<Fault> takeFor(BankOperation operation) {
        Fault fault = faults.get(operation);
        if (fault == null) {
            return Optional.empty();
        }
        Fault remaining = fault.afterCall();
        if (remaining.isExhausted()) {
            faults.remove(operation);
        } else {
            faults.put(operation, remaining);
        }
        return Optional.of(fault);
    }

    @Override
    public synchronized void reset() {
        faults.clear();
    }
}
