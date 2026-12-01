package by.bankagent.contracts.bankadapter;

/** Paths, query parameters and ProblemDetail members of the internal API of {@code bank-adapter}. */
public final class BankAdapterApi {

    public static final String BASE_PATH = "/internal/v1";

    /** GET: {@link ClientProfile}. */
    public static final String CLIENT = BASE_PATH + "/clients/{clientId}";
    /** GET: {@link BalancesResponse}. */
    public static final String BALANCES = CLIENT + "/balances";
    /** GET with {@link #PARAM_NAME}, {@link #PARAM_UNP}: {@link CounterpartyList}. */
    public static final String COUNTERPARTIES = CLIENT + "/counterparties";
    /** GET with the date, status and favorite filters: {@link PaymentList} over all pages of the bank. */
    public static final String PAYMENTS = CLIENT + "/payments";
    /** GET: {@link Payment}. */
    public static final String PAYMENT = PAYMENTS + "/{documentId}";
    /** POST {@link CreatePaymentDraftRequest}: {@link Payment} ready to sign. */
    public static final String PAYMENT_DRAFTS = CLIENT + "/payment-drafts";
    /** POST {@link SignPaymentRequest}: {@link Payment} accepted by the bank. */
    public static final String PAYMENT_SIGNATURE = PAYMENT + "/signature";

    public static final String PARAM_NAME = "name";
    public static final String PARAM_UNP = "unp";
    /** ISO date, inclusive. */
    public static final String PARAM_DATE_FROM = "dateFrom";
    /** ISO date, inclusive. */
    public static final String PARAM_DATE_TO = "dateTo";
    /** A {@link PaymentStatus} name. */
    public static final String PARAM_STATUS_CODE = "statusCode";
    public static final String PARAM_FAVORITE = "favorite";

    /** ProblemDetail member of {@code REQUISITE_INVALID}: names of the requisites the bank still considers unfilled. */
    public static final String PROBLEM_MISSING_REQUISITES = "missingRequisites";

    private BankAdapterApi() {
    }
}
