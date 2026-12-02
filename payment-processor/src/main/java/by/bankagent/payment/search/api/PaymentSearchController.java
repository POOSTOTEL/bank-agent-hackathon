package by.bankagent.payment.search.api;

import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSearchResponse;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import by.bankagent.payment.search.PaymentSearch;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentSearchController {

    private final PaymentSearch search;

    PaymentSearchController(PaymentSearch search) {
        this.search = search;
    }

    @PostMapping(PaymentProcessorApi.PAYMENT_SEARCH)
    PaymentSearchResponse search(@PathVariable long clientId, @Valid @RequestBody PaymentSearchRequest request) {
        return search.search(clientId, request);
    }

    @PostMapping(PaymentProcessorApi.PAYMENT_SUMMARY)
    PaymentSummaryResponse summarize(@PathVariable long clientId, @Valid @RequestBody PaymentSummaryRequest request) {
        return search.summarize(clientId, request);
    }
}
