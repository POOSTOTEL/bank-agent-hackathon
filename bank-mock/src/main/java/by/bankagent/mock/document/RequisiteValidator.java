package by.bankagent.mock.document;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import by.bankagent.mock.account.AccountLedger;
import by.bankagent.mock.account.IbanValidator;
import by.bankagent.mock.client.ClientDirectory;
import by.bankagent.mock.common.ApiException;
import org.springframework.stereotype.Component;

/** Format and business checks of requisite values; a failed check is answered with 422. */
@Component
class RequisiteValidator {

    static final String BYN = "933";

    private static final Pattern AMOUNT = Pattern.compile("\\d+\\.\\d{2}");
    private static final Pattern BIC = Pattern.compile("[A-Z0-9]{8}([A-Z0-9]{3})?");
    private static final Pattern COUNTRY_CODE = Pattern.compile("\\d{3}");

    private final IbanValidator ibanValidator;
    private final ClientDirectory clients;
    private final AccountLedger ledger;

    RequisiteValidator(IbanValidator ibanValidator, ClientDirectory clients, AccountLedger ledger) {
        this.ibanValidator = ibanValidator;
        this.clients = clients;
        this.ledger = ledger;
    }

    void validate(long clientId, PaymentAttribute attribute, String value) {
        switch (attribute) {
            case COMMON_COLUMNS_AMOUNT -> require(isPositiveAmount(value),
                    "Сумма платежа должна быть положительным числом с двумя знаками после точки");
            case COMMON_COLUMNS_CUSTOMER_ACCOUNT -> {
                requireIban(attribute, value);
                require(isAccountOfClient(clientId, value),
                        "Счет списания " + value + " не принадлежит клиенту id=" + clientId);
            }
            case COMMON_COLUMNS_CONTRAGENT_ACCOUNT -> requireIban(attribute, value);
            case COMMON_COLUMNS_DOC_DATE -> require(isDate(value),
                    "Некорректная дата документа, ожидается формат ДД.ММ.ГГГГ");
            case COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE -> require(BYN.equals(value),
                    "Документ PAYDOCBY оформляется только в валюте 933 (BYN)");
            case COMMON_COLUMNS_CONTRAGENT_BANK_BIC -> require(BIC.matcher(value).matches(),
                    "Некорректный БИК банка получателя");
            case COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE -> require(COUNTRY_CODE.matcher(value).matches(),
                    "Некорректный код страны банка получателя");
            default -> { }
        }
    }

    private static boolean isPositiveAmount(String value) {
        return AMOUNT.matcher(value).matches() && new BigDecimal(value).signum() > 0;
    }

    private void requireIban(PaymentAttribute attribute, String value) {
        require(ibanValidator.isValid(value), "Некорректный IBAN в реквизите " + attribute);
    }

    private boolean isAccountOfClient(long clientId, String account) {
        return clients.require(clientId).accounts().contains(account) || ledger.hasAccount(clientId, account);
    }

    private static boolean isDate(String value) {
        try {
            LocalDate.parse(value, BankCalendar.DATE);
            return true;
        } catch (DateTimeParseException notDate) {
            return false;
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw ApiException.unprocessable(message);
        }
    }
}
