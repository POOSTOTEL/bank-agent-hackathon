package by.bankagent.agent.support;

import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.ClientType;
import by.bankagent.contracts.bankadapter.CurrencyTotal;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;
import by.bankagent.contracts.payment.AppliedPaymentFilters;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentSearchResponse;
import by.bankagent.contracts.payment.PaymentSort;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.contracts.retrieval.CounterpartyAccount;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.MatchMethod;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Synthetic bank data in the shape the neighbouring services return it. */
public final class TestData {

    public static final long CLIENT_ID = 2000000020L;
    public static final long USER_ID = 30700047L;
    public static final String CLIENT_NAME = "ИП Синтетический";
    public static final String PAYER_ACCOUNT = "BY20AKBB30120000000010000001";
    public static final String ALFA_ACCOUNT = "BY86AKBB30120000000020000101";
    public static final String ALFA_UNP = "200000101";
    public static final long ALFA_DOCUMENT_ID = 9001L;
    public static final String ALFA_REFERENCE = "IFT0000020090001";

    private TestData() {
    }

    public static ClientProfile profile() {
        return new ClientProfile(CLIENT_ID, CLIENT_NAME, "190000020", ClientType.SOLE_PROPRIETOR, List.of(PAYER_ACCOUNT));
    }

    public static BalancesResponse balances() {
        return new BalancesResponse(
                CLIENT_ID,
                List.of(new AccountBalance(PAYER_ACCOUNT, "BYN", Money.parse("44780.00"))),
                List.of(),
                List.of(new CurrencyTotal("BYN", Money.parse("44780.00"))));
    }

    public static Payment alfaPayment() {
        return new Payment(
                ALFA_DOCUMENT_ID, PaymentStatus.EXECUTED, "Исполнен", LocalDate.of(2026, 11, 12), "17",
                Money.parse("840.50"), "BYN", "Оплата по договору № 12", PAYER_ACCOUNT, "190000020", "ООО Альфа",
                ALFA_UNP, ALFA_ACCOUNT, "ОАО Банк", "AKBBBY2X", "BY", "01", "NORMAL", "OUR", ALFA_REFERENCE,
                Instant.parse("2026-11-12T08:00:00Z"), Instant.parse("2026-11-12T08:05:00Z"), false, USER_ID);
    }

    public static PaymentSearchResponse found(Payment... payments) {
        List<SourceRef> sources = List.of(payments).stream()
                .map(payment -> SourceRef.paymentDocument(payment.documentId(), payment.reference()))
                .toList();
        return new PaymentSearchResponse(List.of(payments), payments.length, defaultFilters(), sources, List.of());
    }

    public static PaymentSearchResponse nothingFound(Suggestion... suggestions) {
        return new PaymentSearchResponse(List.of(), 0, defaultFilters(), List.of(), List.of(suggestions));
    }

    public static ResolveCounterpartyResponse alfaCandidate() {
        CounterpartyCandidate alfa = new CounterpartyCandidate(
                "ООО Альфа", ALFA_UNP, "CP-001", null,
                List.of(new CounterpartyAccount(ALFA_ACCOUNT, "CP-001", "ОАО Банк", "AKBBBY2X")),
                0.97, List.of(MatchMethod.TRIGRAM));
        return new ResolveCounterpartyResponse("Альфа", List.of(alfa), List.of(), false, false);
    }

    public static PaymentIntent awaitingIntent(String intentId, String chatId) {
        return intent(intentId, chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null, null);
    }

    public static PaymentIntent intent(
            String intentId,
            String chatId,
            PaymentIntentStatus status,
            @Nullable PaymentIntentCloseReason closeReason,
            @Nullable String bankReference) {
        PaymentRecipient recipient = new PaymentRecipient("ООО Альфа", ALFA_UNP, ALFA_ACCOUNT, "ОАО Банк", "AKBBBY2X");
        SourceRef document = SourceRef.paymentDocument(ALFA_DOCUMENT_ID, ALFA_REFERENCE);
        boolean closed = status != PaymentIntentStatus.AWAITING_CONFIRMATION;
        return new PaymentIntent(
                intentId, CLIENT_ID, chatId, status, closeReason,
                new PaymentRequisites(Money.parse("840.50"), "BYN", "Оплата по договору № 12", PAYER_ACCOUNT, recipient),
                "hash-" + intentId,
                List.of(new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, document),
                        new RequisiteSource(RequisiteField.AMOUNT, document)),
                List.of(), 9100L, closed ? PaymentStatus.ACCEPTED : PaymentStatus.READY_TO_SIGN, bankReference, 3,
                TestClock.START, TestClock.START.plus(Duration.ofMinutes(5)), closed ? TestClock.START : null);
    }

    private static AppliedPaymentFilters defaultFilters() {
        return new AppliedPaymentFilters(
                null, null, null, null, null, null, null,
                List.of(PaymentStatus.EXECUTED, PaymentStatus.ACCEPTED), PaymentSort.DATE_DESC, 20);
    }
}
