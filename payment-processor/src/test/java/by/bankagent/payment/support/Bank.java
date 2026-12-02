package by.bankagent.payment.support;

import by.bankagent.contracts.bankadapter.Counterparty;

/** Synthetic bank data the tests are written against. */
public final class Bank {

    public static final long CLIENT = 2000000020L;
    public static final long OTHER_CLIENT = 2000000021L;
    public static final long BANK_USER = 30700047L;

    public static final String ACCOUNT_MAIN = "BY23BPSB30121962750139330010";
    public static final String ACCOUNT_SECOND = "BY54BPSB30121692710539330020";
    public static final String ACCOUNT_USD = "BY71BPSB30121962750139330840";
    public static final String ACCOUNT_EUR = "BY18BPSB30121962750139330978";
    /** UNP of the client in the bank profile served by {@code BankAdapterFake#hasClient}. */
    public static final String CLIENT_UNP = "791006979";
    public static final String FOREIGN_ACCOUNT = "BY11BPSB30120000000000000099";

    public static final String BANK_NAME = "ОАО 'СБЕР БАНК' Г.МИНСК";
    public static final String BANK_BIC = "BPSBBY2X";

    public static final Counterparty ALFA = new Counterparty(
            "CP-001", "ООО Альфа", "200000101", "BY02BPSB30121962750139330000", BANK_NAME, BANK_BIC);
    public static final Counterparty BETA = new Counterparty(
            "CP-002", "ООО Бета", "200000102", "BY28BPSB30121962750118273645", BANK_NAME, BANK_BIC);
    public static final Counterparty ASTRA_FIRST = new Counterparty(
            "CP-007", "ООО АСТРА", "200000107", "BY86BPSB30121000000000000007", BANK_NAME, BANK_BIC);
    public static final Counterparty ASTRA_SECOND = new Counterparty(
            "CP-016", "ООО АСТРА", "200000107", "BY59BPSB30121000000000000016", "ОАО 'БЕЛАРУСБАНК'", "AKBBBY2X");

    private Bank() {
    }
}
