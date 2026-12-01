package by.bankagent.mock.fault;

import java.util.List;

import by.bankagent.mock.common.BankOperation;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Control API of the mock, outside the bank specification: makes chosen bank operations fail or slow down. */
@RestController
@RequestMapping("/mock/faults")
class FaultController {

    private final FaultRegistry faults;

    FaultController(FaultRegistry faults) {
        this.faults = faults;
    }

    @GetMapping
    List<FaultView> list() {
        return faults.active().entrySet().stream()
                .map(entry -> FaultView.of(entry.getKey(), entry.getValue()))
                .toList();
    }

    @PutMapping("/{operation}")
    FaultView inject(@PathVariable BankOperation operation, @RequestBody FaultRequest request) {
        Fault fault = request.toFault();
        faults.put(operation, fault);
        return FaultView.of(operation, fault);
    }

    @DeleteMapping("/{operation}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable BankOperation operation) {
        faults.remove(operation);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeAll() {
        faults.reset();
    }

    record FaultView(BankOperation operation, @Nullable Integer status, @Nullable Integer remainingCalls,
                     long delayMs) {

        static FaultView of(BankOperation operation, Fault fault) {
            Integer status = fault.status() == null ? null : fault.status().value();
            return new FaultView(operation, status, fault.remainingCalls(), fault.delay().toMillis());
        }
    }
}
