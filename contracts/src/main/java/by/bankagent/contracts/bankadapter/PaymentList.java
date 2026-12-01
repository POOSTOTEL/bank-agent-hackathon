package by.bankagent.contracts.bankadapter;

import java.util.List;

public record PaymentList(List<Payment> items) {

    public PaymentList {
        items = List.copyOf(items);
    }
}
