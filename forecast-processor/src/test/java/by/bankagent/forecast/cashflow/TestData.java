package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/** Builders of domain objects for tests; the account and requisites are synthetic. */
public final class TestData {

    public static final String ACCOUNT = "BY66BPSB30121962750139330012";
    public static final String SECOND_ACCOUNT = "BY54BPSB30121692710539330020";
    public static final String CURRENCY = "BYN";
    public static final Recipient LANDLORD = new Recipient("200000117", "ООО Складской комплекс Орбита");
    public static final Recipient TELECOM = new Recipient("200000119", "ООО Телеком Сфера");
    public static final Recipient SUPPLIER = new Recipient("200000106", "ООО Дзета");
    public static final RegularityRules RULES = new RegularityRules(3, 28, 31, 1, new BigDecimal("0.15"), 3);

    private TestData() {
    }

    public static ExecutedPayment executed(long documentId, String date, String amount, Recipient recipient) {
        return new ExecutedPayment(
                documentId,
                "IFT00000" + documentId,
                LocalDate.parse(date),
                new BigDecimal(amount),
                ACCOUNT,
                recipient,
                "Оплата по договору, документ " + documentId);
    }

    public static AcceptedDocument accepted(long documentId, @Nullable String date, String amount, Recipient recipient) {
        return new AcceptedDocument(
                documentId,
                date == null ? null : LocalDate.parse(date),
                new BigDecimal(amount),
                ACCOUNT,
                recipient,
                "Оплата по счёту, документ " + documentId);
    }

    public static AccountFunds funds(String account, String balance) {
        return new AccountFunds(account, CURRENCY, new BigDecimal(balance));
    }
}
