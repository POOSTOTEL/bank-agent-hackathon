package by.bankagent.bankadapter.payment;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Requisites of a PAYDOCBY document under the names the bank gives them in the EAV form.
 * The constant name is the bank's {@code enumName}.
 */
enum PaymentAttribute {
    PAYMENT_TYPE("paymentType", true),
    PAYMENT_URGENCY("paymentUrgency", true),
    CHARGES_TYPE("chargesType", true),
    COMMON_COLUMNS_DOC_DATE("documentDate", true),
    COMMON_COLUMNS_DOC_NUMBER("documentNumber", true),
    COMMON_COLUMNS_CUSTOMER_ACCOUNT("payerAccount", true),
    COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE("currency", true),
    COMMON_COLUMNS_AMOUNT("amount", true),
    PAYMENT_PURPOSE("purpose", true),
    COMMON_COLUMNS_CONTRAGENT("recipientName", true),
    COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER("recipientUnp", true),
    COMMON_COLUMNS_CONTRAGENT_ACCOUNT("recipientAccount", true),
    CONTRAGENT_BANK_NAME("recipientBankName", true),
    COMMON_COLUMNS_CONTRAGENT_BANK_BIC("recipientBankBic", true),
    COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE("recipientBankCountryCode", true),
    COMMON_COLUMNS_CUSTOMER_UNP("payerUnp", false),
    COMMON_COLUMNS_DOC_REFERENCE("reference", false),
    COMMON_COLUMNS_DATE_RECEIVED("receivedAt", false),
    COMMON_COLUMNS_DATE_EXECUTION("executedAt", false);

    private static final Map<String, PaymentAttribute> BY_BANK_NAME =
            Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(Enum::name, Function.identity()));

    private final String requisiteName;
    private final boolean editable;

    PaymentAttribute(String requisiteName, boolean editable) {
        this.requisiteName = requisiteName;
        this.editable = editable;
    }

    static Optional<PaymentAttribute> ofBankName(String enumName) {
        return Optional.ofNullable(BY_BANK_NAME.get(enumName));
    }

    /** Requisites a client fills; the rest are set by the bank. */
    static List<PaymentAttribute> editable() {
        return Arrays.stream(values()).filter(attribute -> attribute.editable).toList();
    }

    /** Name of the requisite in the typed payment of the internal API, for example {@code recipientAccount}. */
    String requisiteName() {
        return requisiteName;
    }
}
