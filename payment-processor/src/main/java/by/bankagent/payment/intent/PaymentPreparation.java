package by.bankagent.payment.intent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.PaymentWarningCode;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.payment.intent.infra.BankRequisites;
import by.bankagent.payment.intent.infra.IntentRepository;
import by.bankagent.payment.text.UserTexts;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Prepares a payment: reads the requisites from the bank by the reference in the request, creates the
 * bank draft and opens an intent that waits for the user's confirmation. Nothing is signed here.
 */
@Service
public class PaymentPreparation {

    /** The shape of the dialog identifiers accepted by the call context: the chat id ends up in logs and audit. */
    private static final Pattern CHAT_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");
    private static final String CHAT_ID_FIELD = "chatId";
    private static final String CHAT_ID_VIOLATION = "violation.chatId";
    private static final String INSUFFICIENT_FUNDS_TEXT = "warning.INSUFFICIENT_FUNDS";

    private final BankRequisites bank;
    private final IntentRepository repository;
    private final IntentTransitions transitions;
    private final IntentProperties properties;
    private final IntentClock clock;
    private final UserTexts texts;

    PaymentPreparation(
            BankRequisites bank, IntentRepository repository, IntentTransitions transitions,
            IntentProperties properties, IntentClock clock, UserTexts texts) {
        this.bank = bank;
        this.repository = repository;
        this.transitions = transitions;
        this.properties = properties;
        this.clock = clock;
        this.texts = texts;
    }

    /**
     * @throws ApiException {@code PAYMENT_ALREADY_PREPARED_IN_TURN} before anything is asked from the bank when
     *                      the request's turn has already prepared a different payment
     */
    public Intent prepare(long clientId, PreparePaymentRequest request) {
        BankUser.requirePresent();
        requireSingleSource(request);
        requireChatId(request.chatId());
        if (request.amount() != null) {
            RequisitesAssembly.requireValidAmount(request.amount());
        }
        @Nullable PreparationTurn turn = request.turnId() == null
                ? null
                : PreparationTurn.of(clientId, request, request.turnId());
        Optional<Intent> preparedInTurn = preparedInTurn(clientId, turn);
        if (preparedInTurn.isPresent()) {
            return preparedInTurn.get();
        }
        requireChatNotBeingSigned(clientId, request.chatId());

        ClientAccounts client = bank.clientAccounts(clientId);
        if (request.currency() != null) {
            client = bank.withCurrencies(clientId, client);
        }
        List<DirectoryEntry> directory = bank.counterpartyDirectory(clientId);
        Optional<SourceDocument> document = Optional.ofNullable(request.basedOnDocumentId())
                .map(documentId -> bank.document(clientId, documentId));
        AssembledRequisites assembled = RequisitesAssembly.assemble(clientId, request, client, directory, document);

        AccountFunds funds = bank.funds(clientId, assembled.payerAccount());
        requireStatedCurrency(request.currency(), funds, client);
        requireAmountInTheDebitedCurrency(request, document, funds);
        PaymentRequisites requisites = new PaymentRequisites(
                assembled.amount(), funds.currency(), assembled.purpose(), assembled.payerAccount(),
                assembled.recipient());
        UUID intentId = turn == null ? UUID.randomUUID() : turn.intentId(clientId);
        BankDraft draft = bank.createDraft(clientId, intentId, requisites, assembled.technical());
        Intent intent = Intent.awaitingConfirmation(
                intentId, clientId, request.chatId(), requisites, assembled.sources(),
                insufficientFundsWarning(funds, requisites.amount()), draft, properties.otpAttempts(), clock.now(),
                properties.timeToLive());
        return open(intent, turn);
    }

    private Intent open(Intent intent, @Nullable PreparationTurn turn) {
        try {
            return transitions.open(intent, turn);
        } catch (DuplicateKeyException concurrentPreparation) {
            // A retry of this request, or another request of the same turn, got there first.
            Optional<Intent> preparedInTurn = preparedInTurn(intent.clientId(), turn);
            if (preparedInTurn.isPresent()) {
                return preparedInTurn.get();
            }
            // Another payment was prepared in this chat between our check and insert: it is now the one to supersede.
            return transitions.open(intent, turn);
        }
    }

    /**
     * The intent this very request has already prepared in its turn, for a retry, as it is now: it may have been
     * cancelled, replaced or have expired since, and an overdue one is shown expired as on any read.
     *
     * @throws ApiException {@code PAYMENT_ALREADY_PREPARED_IN_TURN} when the turn prepared a different payment
     */
    private Optional<Intent> preparedInTurn(long clientId, @Nullable PreparationTurn turn) {
        if (turn == null) {
            return Optional.empty();
        }
        Optional<PreparedInTurn> prepared = repository.findPreparedInTurn(clientId, turn.turnId());
        if (prepared.isEmpty()) {
            return Optional.empty();
        }
        Intent intent = prepared.get().intent();
        if (!prepared.get().requestFingerprint().equals(turn.requestFingerprint())) {
            throw new ApiException(PaymentErrorCode.PAYMENT_ALREADY_PREPARED_IN_TURN)
                    .withProperty(PaymentProcessorApi.PROBLEM_INTENT_ID, intent.id().toString());
        }
        return Optional.of(intent.isOverdue(clock.now()) ? transitions.expireIfOverdue(intent.id()) : intent);
    }

    /**
     * An amount repeated from the document is a number in the document's currency: debited from an account in
     * another currency it would mean another sum, so the caller has to state the amount.
     */
    private static void requireAmountInTheDebitedCurrency(
            PreparePaymentRequest request, Optional<SourceDocument> document, AccountFunds funds) {
        if (request.amount() != null || document.isEmpty()) {
            return;
        }
        String documentCurrency = document.get().currency();
        if (documentCurrency != null && !documentCurrency.equals(funds.currency())) {
            throw new ApiException(PaymentErrorCode.PAYMENT_AMOUNT_IN_OTHER_CURRENCY, documentCurrency, funds.currency())
                    .withProperty(PaymentProcessorApi.PROBLEM_DOCUMENT_CURRENCY, documentCurrency)
                    .withProperty(PaymentProcessorApi.PROBLEM_CURRENCY, funds.currency())
                    .withProperty(PaymentProcessorApi.PROBLEM_MISSING, List.of(RequisiteField.AMOUNT));
        }
    }

    /** The bank debits the account in its own currency: a payment is never prepared in another one than asked. */
    private static void requireStatedCurrency(@Nullable String currency, AccountFunds funds, ClientAccounts client) {
        if (currency != null && !currency.equals(funds.currency())) {
            throw PayerAccountSelection.currencyUnavailable(currency, client.distinctCurrencies());
        }
    }

    /** Fails before a draft is created in the bank when the chat's current intent is being signed. */
    private void requireChatNotBeingSigned(long clientId, String chatId) {
        Instant now = clock.now();
        repository.findAwaitingConfirmation(clientId, chatId).ifPresent(awaiting ->
                awaiting.requireNoSignatureInProgress(now, properties.signatureClaimTimeout()));
    }

    private List<PaymentWarning> insufficientFundsWarning(AccountFunds funds, Money required) {
        BigDecimal shortfall = required.amount().subtract(funds.available().amount());
        if (shortfall.signum() <= 0) {
            return List.of();
        }
        Money missing = new Money(shortfall);
        String message = texts.text(INSUFFICIENT_FUNDS_TEXT, funds.account(), funds.available().toString(),
                required.toString(), missing.toString(), funds.currency());
        return List.of(new PaymentWarning(
                PaymentWarningCode.INSUFFICIENT_FUNDS, message, funds.available(), required, missing));
    }

    private static void requireSingleSource(PreparePaymentRequest request) {
        if ((request.basedOnDocumentId() == null) == (request.counterpartyId() == null)) {
            throw new ApiException(PaymentErrorCode.PAYMENT_SOURCE_INVALID);
        }
    }

    private void requireChatId(String chatId) {
        if (!CHAT_ID.matcher(chatId).matches()) {
            throw new ApiException(CommonErrorCode.VALIDATION_FAILED).withProperty(ProblemProperties.VIOLATIONS,
                    List.of(new FieldViolation(CHAT_ID_FIELD, texts.text(CHAT_ID_VIOLATION))));
        }
    }
}
