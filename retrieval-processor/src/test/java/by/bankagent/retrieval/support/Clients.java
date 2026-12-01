package by.bankagent.retrieval.support;

import static by.bankagent.retrieval.support.BankAdapterStub.counterparty;
import static by.bankagent.retrieval.support.BankAdapterStub.payment;

import by.bankagent.contracts.bankadapter.PaymentStatus;

/** Clients of the synthetic bank data set, reduced to what counterparty search depends on. */
public final class Clients {

    /** Suppliers with distinct names and regular recipients; no payments to anyone outside the directory. */
    public static final long VASIN = 2000000020L;
    /** Two counterparties with look-alike names. */
    public static final long KHMURY = 2000000023L;
    /** A counterparty with two accounts and a recipient known only from payments. */
    public static final long NEFTEKHIM = 2000000030L;
    /** No counterparties and no payments. */
    public static final long EMPTY = 2000000033L;

    public static final String ASTRA_UNP = "200000107";
    public static final String ASTRA_FIRST_ACCOUNT = "BY96BPSB30121962750139390000";
    public static final String ASTRA_SECOND_ACCOUNT = "BY47BPSB30121962750139400000";
    public static final String THETA_ACCOUNT = "BY43BPSB30121962750139480000";
    public static final long THETA_LATEST_DOCUMENT = 20095380L;

    private Clients() {
    }

    public static void describeTo(BankAdapterStub bankAdapter) {
        bankAdapter.hasDirectory(VASIN,
                counterparty("CP-001", "ООО Альфа", "200000101", "BY02BPSB30121962750139330000"),
                counterparty("CP-002", "ООО Бета", "200000102", "BY28BPSB30121962750118273645"),
                counterparty("CP-003", "ООО Гамма", "200000103", "BY98BPSB30121962750139350000"),
                counterparty("CP-018", "ООО Бизнес-центр Меридиан", "200000118", "BY18BPSB30121962750139480000"),
                counterparty("CP-020", "Налоговая инспекция Северного района", "200000120",
                        "BY20BPSB30121962750139500000"),
                counterparty("CP-021", "ООО Телеком Сфера", "200000121", "BY21BPSB30121962750139510000"));
        bankAdapter.hasPayments(VASIN,
                payment(20095201L, PaymentStatus.EXECUTED, "ООО Альфа", "200000101", "BY02BPSB30121962750139330000"));

        bankAdapter.hasDirectory(KHMURY,
                counterparty("CP-023", "ООО Вектор", "200000123", "BY23BPSB30121962750139530000"),
                counterparty("CP-024", "ООО Вектор Плюс", "200000124", "BY24BPSB30121962750139540000"));
        bankAdapter.hasPayments(KHMURY);

        bankAdapter.hasDirectory(NEFTEKHIM,
                counterparty("CP-007", "ООО АСТРА", ASTRA_UNP, ASTRA_FIRST_ACCOUNT),
                counterparty("CP-009", "ООО Каппа", "200000109", "BY09BPSB30121962750139410000"),
                counterparty("CP-010", "ООО Омикрон", "200000110", "BY10BPSB30121962750139420000"),
                counterparty("CP-016", "ООО АСТРА", ASTRA_UNP, ASTRA_SECOND_ACCOUNT),
                counterparty("CP-017", "ООО Омикрон", "200000110", "BY17BPSB30121962750139490000"));
        bankAdapter.hasPayments(NEFTEKHIM,
                payment(20095210L, PaymentStatus.EXECUTED, "ООО Тета", "200000108", THETA_ACCOUNT),
                payment(THETA_LATEST_DOCUMENT, PaymentStatus.ACCEPTED, "ООО Тета", "200000108", THETA_ACCOUNT),
                payment(20095390L, PaymentStatus.REJECTED, "ООО Сигма", "200000111", "BY11BPSB30121962750139430000"),
                payment(20095391L, PaymentStatus.DRAFT, "ООО Омега", "200000112", "BY12BPSB30121962750139440000"),
                payment(20095392L, PaymentStatus.DRAFT, null, null, null),
                payment(20095300L, PaymentStatus.EXECUTED, "ООО Каппа", "200000109", "BY09BPSB30121962750139410000"));

        bankAdapter.hasDirectory(EMPTY);
        bankAdapter.hasPayments(EMPTY);
    }
}
