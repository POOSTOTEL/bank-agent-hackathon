package by.bankagent.mock.document;

import java.util.Arrays;

import by.bankagent.mock.common.ApiException;

/** Requisites of a PAYDOCBY document, declared in the order the bank returns them. */
public enum PaymentAttribute {
    PAYMENT_TYPE(true),
    COMMON_COLUMNS_CUSTOMER_UNP(false),
    CONTRAGENT_BANK_NAME(true),
    PAYMENT_PURPOSE(true),
    PAYMENT_URGENCY(true),
    CHARGES_TYPE(true),
    COMMON_COLUMNS_DOC_DATE(true),
    COMMON_COLUMNS_DOC_NUMBER(true),
    COMMON_COLUMNS_CUSTOMER_ACCOUNT(true),
    COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE(true),
    COMMON_COLUMNS_CONTRAGENT(true),
    COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER(true),
    COMMON_COLUMNS_CONTRAGENT_ACCOUNT(true),
    COMMON_COLUMNS_CONTRAGENT_BANK_BIC(true),
    COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE(true),
    COMMON_COLUMNS_AMOUNT(true),
    COMMON_COLUMNS_DATE_RECEIVED(false),
    COMMON_COLUMNS_DATE_EXECUTION(false),
    COMMON_COLUMNS_DOC_REFERENCE(false);

    private final boolean editable;

    PaymentAttribute(boolean editable) {
        this.editable = editable;
    }

    static PaymentAttribute parse(String name) {
        return Arrays.stream(values())
                .filter(attribute -> attribute.name().equals(name))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("Неизвестный реквизит " + name));
    }

    public boolean isEditable() {
        return editable;
    }
}
