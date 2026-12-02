package by.bankagent.contracts.payment;

/** Paths, query parameters and ProblemDetail members of the internal API of {@code payment-processor}. */
public final class PaymentProcessorApi {

    public static final String BASE_PATH = "/internal/v1";

    /** POST {@link PaymentSearchRequest}: {@link PaymentSearchResponse}. */
    public static final String PAYMENT_SEARCH = BASE_PATH + "/clients/{clientId}/payments/search";
    /** POST {@link PaymentSummaryRequest}: {@link PaymentSummaryResponse}, totals over every matching payment. */
    public static final String PAYMENT_SUMMARY = BASE_PATH + "/clients/{clientId}/payments/summary";
    /**
     * POST {@link PreparePaymentRequest}: 201 with {@link PaymentIntent}.
     * GET with {@link #PARAM_CHAT_ID}, {@link #PARAM_STATUS}: {@link PaymentIntentList}, newest first.
     */
    public static final String CLIENT_PAYMENT_INTENTS = BASE_PATH + "/clients/{clientId}/payment-intents";
    /** GET: {@link PaymentIntent}. The owner is checked against the header {@code X-Client-Id}. */
    public static final String PAYMENT_INTENT = BASE_PATH + "/payment-intents/{intentId}";
    /** POST {@link ConfirmPaymentRequest}: {@link PaymentIntent} in {@code CONFIRMED}. The only path to a signature. */
    public static final String PAYMENT_INTENT_CONFIRM = PAYMENT_INTENT + "/confirm";
    /** POST without a body: {@link PaymentIntent} in {@code CANCELLED}. */
    public static final String PAYMENT_INTENT_CANCEL = PAYMENT_INTENT + "/cancel";

    public static final String PARAM_CHAT_ID = "chatId";
    /** A {@link PaymentIntentStatus} name. */
    public static final String PARAM_STATUS = "status";

    /** Member of {@code PAYMENT_CLARIFICATION_REQUIRED}: list of {@link PaymentClarification}. */
    public static final String PROBLEM_CLARIFICATIONS = "clarifications";
    /** Member of {@code PAYMENT_DETAILS_MISSING}: list of {@link RequisiteField} names the caller has to supply. */
    public static final String PROBLEM_MISSING = "missing";
    /** Member of {@code OTP_INVALID}: how many attempts are left before the intent fails. */
    public static final String PROBLEM_ATTEMPTS_LEFT = "attemptsLeft";
    /** Member of {@code COUNTERPARTY_AMBIGUOUS}: list of {@code CounterpartyCandidate} to choose from. */
    public static final String PROBLEM_CANDIDATES = "candidates";

    /** Member of {@code PAYMENT_AMOUNT_IN_OTHER_CURRENCY}: the ISO 4217 code of the repeated document's amount. */
    public static final String PROBLEM_DOCUMENT_CURRENCY = "documentCurrency";
    /**
     * Member of {@code PAYMENT_CURRENCY_UNAVAILABLE}: the ISO 4217 code the user asked to pay in; of
     * {@code PAYMENT_AMOUNT_IN_OTHER_CURRENCY}: the currency of the account the payment is debited from.
     */
    public static final String PROBLEM_CURRENCY = "currency";
    /** Member of {@code PAYMENT_CURRENCY_UNAVAILABLE}: ISO 4217 codes of the client's accounts, sorted, without repeats. */
    public static final String PROBLEM_ACCOUNT_CURRENCIES = "accountCurrencies";
    /** Member of {@code PAYMENT_ALREADY_PREPARED_IN_TURN}: id of the intent the turn has already prepared. */
    public static final String PROBLEM_INTENT_ID = "intentId";

    private PaymentProcessorApi() {
    }
}
