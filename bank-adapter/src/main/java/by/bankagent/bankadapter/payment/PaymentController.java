package by.bankagent.bankadapter.payment;

import java.time.LocalDate;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.CreatePaymentDraftRequest;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentList;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.bankadapter.SignPaymentRequest;
import by.bankagent.contracts.common.HeaderNames;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentController {

    private final PaymentQueryService payments;
    private final PaymentDraftService drafts;
    private final PaymentSignatureService signatures;

    PaymentController(PaymentQueryService payments, PaymentDraftService drafts, PaymentSignatureService signatures) {
        this.payments = payments;
        this.drafts = drafts;
        this.signatures = signatures;
    }

    @GetMapping(BankAdapterApi.PAYMENTS)
    PaymentList payments(
            @PathVariable long clientId,
            @RequestParam(name = BankAdapterApi.PARAM_DATE_FROM, required = false)
            @DateTimeFormat(iso = ISO.DATE) @Nullable LocalDate dateFrom,
            @RequestParam(name = BankAdapterApi.PARAM_DATE_TO, required = false)
            @DateTimeFormat(iso = ISO.DATE) @Nullable LocalDate dateTo,
            @RequestParam(name = BankAdapterApi.PARAM_STATUS_CODE, required = false) @Nullable PaymentStatus status,
            @RequestParam(name = BankAdapterApi.PARAM_FAVORITE, required = false) @Nullable Boolean favorite) {
        return payments.payments(clientId, new PaymentFilter(dateFrom, dateTo, status, favorite));
    }

    @GetMapping(BankAdapterApi.PAYMENT)
    Payment payment(@PathVariable long clientId, @PathVariable long documentId) {
        return payments.payment(clientId, documentId);
    }

    @PostMapping(BankAdapterApi.PAYMENT_DRAFTS)
    Payment createDraft(
            @PathVariable long clientId,
            @RequestHeader(HeaderNames.USER_ID) long userId,
            @RequestHeader(HeaderNames.IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody CreatePaymentDraftRequest request) {
        return drafts.createDraft(clientId, userId, idempotencyKey, request);
    }

    @PostMapping(BankAdapterApi.PAYMENT_SIGNATURE)
    Payment sign(
            @PathVariable long clientId,
            @PathVariable long documentId,
            @RequestHeader(HeaderNames.USER_ID) long userId,
            @RequestHeader(HeaderNames.IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody SignPaymentRequest request) {
        return signatures.sign(clientId, documentId, userId, idempotencyKey, request.otp());
    }
}
