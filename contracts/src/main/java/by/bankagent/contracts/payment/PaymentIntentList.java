package by.bankagent.contracts.payment;

import java.util.List;

public record PaymentIntentList(List<PaymentIntent> items) {

    public PaymentIntentList {
        items = List.copyOf(items);
    }
}
