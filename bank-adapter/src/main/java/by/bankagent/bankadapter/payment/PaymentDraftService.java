package by.bankagent.bankadapter.payment;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.bankadapter.bank.BankAttribute;
import by.bankagent.bankadapter.bank.BankDocument;
import by.bankagent.bankadapter.bank.BankGateway;
import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.CreatePaymentDraftRequest;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Service
class PaymentDraftService {

    private final BankGateway bank;
    private final PaymentDocumentMapper mapper;
    private final BankAdapterProperties.DraftDefaults defaults;
    private final ZoneId bankZone;
    private final Clock clock;

    PaymentDraftService(
            BankGateway bank, PaymentDocumentMapper mapper, BankAdapterProperties properties, Clock clock) {
        this.bank = bank;
        this.mapper = mapper;
        this.defaults = properties.draftDefaults();
        this.bankZone = properties.bankZone();
        this.clock = clock;
    }

    /**
     * Creates a draft in the bank and fills all its requisites.
     *
     * @param userId         bank user recorded as the creator
     * @param idempotencyKey key of the caller: a repeated call fills the same draft instead of creating another
     * @return the draft ready to sign
     * @throws ApiException {@code REQUISITE_INVALID} when the bank refused a requisite or still considers the draft incomplete
     */
    Payment createDraft(long clientId, long userId, String idempotencyKey, CreatePaymentDraftRequest request) {
        long documentId = bank.createDraft(clientId, userId, idempotencyKey);
        BankDocument document = bank.fillDraft(clientId, documentId, requisites(request, documentId));
        Payment draft = mapper.toPayment(document);
        if (draft.status() != PaymentStatus.READY_TO_SIGN) {
            throw new ApiException(CommonErrorCode.REQUISITE_INVALID, bankExplanation(document))
                    .withProperty(BankAdapterApi.PROBLEM_MISSING_REQUISITES, mapper.unfilledRequisites(document));
        }
        return draft;
    }

    private List<BankAttribute> requisites(CreatePaymentDraftRequest request, long documentId) {
        PaymentRecipient recipient = request.recipient();
        return List.of(
                requisite(PaymentAttribute.PAYMENT_TYPE, given(request.paymentType(), defaults.paymentType())),
                requisite(PaymentAttribute.PAYMENT_URGENCY,
                        given(request.paymentUrgency(), defaults.paymentUrgency())),
                requisite(PaymentAttribute.CHARGES_TYPE, given(request.chargesType(), defaults.chargesType())),
                requisite(PaymentAttribute.COMMON_COLUMNS_DOC_DATE,
                        BankFormats.DATE.format(LocalDate.now(clock.withZone(bankZone)))),
                // The bank assigns the identifier once per idempotency key, so a repeated call keeps the number.
                requisite(PaymentAttribute.COMMON_COLUMNS_DOC_NUMBER,
                        given(request.documentNumber(), Long.toString(documentId))),
                requisite(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_ACCOUNT, request.payerAccount()),
                requisite(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE, defaults.currencyCode()),
                requisite(PaymentAttribute.COMMON_COLUMNS_AMOUNT, request.amount().toString()),
                requisite(PaymentAttribute.PAYMENT_PURPOSE, request.purpose()),
                requisite(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT, recipient.name()),
                requisite(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER, recipient.unp()),
                requisite(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_ACCOUNT, recipient.account()),
                requisite(PaymentAttribute.CONTRAGENT_BANK_NAME, recipient.bankName()),
                requisite(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_BANK_BIC, recipient.bankBic()),
                requisite(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE,
                        given(request.recipientBankCountryCode(), defaults.recipientBankCountryCode())));
    }

    private static BankAttribute requisite(PaymentAttribute attribute, String value) {
        return new BankAttribute(attribute.name(), value);
    }

    private static String given(@Nullable String value, String otherwise) {
        return value == null || value.isBlank() ? otherwise : value;
    }

    /** What the bank says about the incomplete draft: its comment on the status, otherwise the status itself. */
    private static String bankExplanation(BankDocument document) {
        BankDocument.Status status = document.status();
        if (status.businessDescription() != null) {
            return status.businessDescription();
        }
        return status.name() != null ? status.name() : Integer.toString(status.id());
    }
}
