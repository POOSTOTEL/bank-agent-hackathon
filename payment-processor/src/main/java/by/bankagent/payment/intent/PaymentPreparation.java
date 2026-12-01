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
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.PaymentWarningCode;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.payment.intent.infra.BankRequisites;
import by.bankagent.payment.intent.infra.IntentRepository;
import by.bankagent.payment.text.UserTexts;
import by.bankagent.platform.error.ApiException;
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

    public Intent prepare(long clientId, PreparePaymentRequest request) {
        BankUser.requirePresent();
        requireSingleSource(request);
        requireChatId(request.chatId());
        if (request.amount() != null) {
            RequisitesAssembly.requireValidAmount(request.amount());
        }
        requireChatNotBeingSigned(clientId, request.chatId());

        List<String> clientAccounts = bank.clientAccounts(clientId);
        List<DirectoryEntry> directory = bank.counterpartyDirectory(clientId);
        Optional<SourceDocument> document = Optional.ofNullable(request.basedOnDocumentId())
                .map(documentId -> bank.document(clientId, documentId));
        AssembledRequisites assembled =
                RequisitesAssembly.assemble(clientId, request, clientAccounts, directory, document);

        AccountFunds funds = bank.funds(clientId, assembled.payerAccount());
        PaymentRequisites requisites = new PaymentRequisites(
                assembled.amount(), funds.currency(), assembled.purpose(), assembled.payerAccount(),
                assembled.recipient());
        UUID intentId = UUID.randomUUID();
        BankDraft draft = bank.createDraft(clientId, intentId, requisites, assembled.technical());
        Intent intent = Intent.awaitingConfirmation(
                intentId, clientId, request.chatId(), requisites, assembled.sources(),
                insufficientFundsWarning(funds, requisites.amount()), draft, properties.otpAttempts(), clock.now(),
                properties.timeToLive());
        return open(intent);
    }

    private Intent open(Intent intent) {
        try {
            return transitions.open(intent);
        } catch (DuplicateKeyException concurrentPreparation) {
            // Another payment was prepared in this chat between our check and insert: it is now the one to supersede.
            return transitions.open(intent);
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
