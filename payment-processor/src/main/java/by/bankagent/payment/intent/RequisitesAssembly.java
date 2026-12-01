package by.bankagent.payment.intent;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentClarification;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/**
 * Builds the requisites of a new payment from the request and the bank data. The request contributes
 * the amount, the purpose and choices among bank-provided options; the recipient comes from the bank only.
 */
public final class RequisitesAssembly {

    private static final int MAX_FRACTION_DIGITS = 2;

    private RequisitesAssembly() {
    }

    /** The amount is positive and has at most two fraction digits. */
    public static void requireValidAmount(Money amount) {
        BigDecimal value = amount.amount();
        if (value.signum() <= 0 || value.scale() > MAX_FRACTION_DIGITS) {
            throw new ApiException(PaymentErrorCode.PAYMENT_AMOUNT_INVALID);
        }
    }

    /**
     * @param clientAccounts accounts of the client's bank profile
     * @param directory      the client's counterparty directory
     * @param document       the document named by {@code basedOnDocumentId}; empty for a payment by {@code counterpartyId}
     * @throws ApiException {@code PAYMENT_DETAILS_MISSING} with the missing fields, or
     *                      {@code PAYMENT_CLARIFICATION_REQUIRED} with every choice the user has to make
     */
    public static AssembledRequisites assemble(
            long clientId, PreparePaymentRequest request, List<String> clientAccounts, List<DirectoryEntry> directory,
            Optional<SourceDocument> document) {
        Selection<RecipientRecord> recipient = document
                .map(source -> RecipientSelection.fromDocument(source, directory, request.counterpartyAccountChoice()))
                .orElseGet(() -> RecipientSelection.fromDirectory(
                        requireCounterpartyId(request), directory, request.counterpartyAccountChoice()));
        Optional<Sourced<Money>> amount = requested(request.amount())
                .or(() -> document.flatMap(source -> documented(source.amount(), source)));
        Optional<Sourced<String>> purpose = requested(blankToNull(request.purpose()))
                .or(() -> document.flatMap(source -> documented(blankToNull(source.purpose()), source)));
        requireNothingMissing(amount, purpose, recipient);
        requireValidAmount(amount.orElseThrow().value());
        Selection<Sourced<String>> payerAccount =
                PayerAccountSelection.select(clientId, clientAccounts, document, request.payerAccount());

        if (recipient instanceof Selection.Chosen<RecipientRecord>(RecipientRecord chosenRecipient)
                && payerAccount instanceof Selection.Chosen<Sourced<String>>(Sourced<String> chosenAccount)) {
            List<RequisiteSource> sources = new ArrayList<>();
            sources.add(new RequisiteSource(RequisiteField.AMOUNT, amount.orElseThrow().source()));
            sources.add(new RequisiteSource(RequisiteField.PURPOSE, purpose.orElseThrow().source()));
            sources.add(new RequisiteSource(RequisiteField.PAYER_ACCOUNT, chosenAccount.source()));
            sources.addAll(chosenRecipient.requisiteSources());
            return new AssembledRequisites(
                    amount.orElseThrow().value(), purpose.orElseThrow().value(), chosenAccount.value(),
                    chosenRecipient.toPaymentRecipient(), sources,
                    document.map(SourceDocument::technical).orElse(TechnicalRequisites.ADAPTER_DEFAULTS));
        }
        List<PaymentClarification> clarifications = new ArrayList<>();
        addClarification(clarifications, recipient);
        addClarification(clarifications, payerAccount);
        throw new ApiException(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED)
                .withProperty(PaymentProcessorApi.PROBLEM_CLARIFICATIONS, clarifications);
    }

    private static String requireCounterpartyId(PreparePaymentRequest request) {
        if (request.counterpartyId() == null) {
            throw new ApiException(PaymentErrorCode.PAYMENT_SOURCE_INVALID);
        }
        return request.counterpartyId();
    }

    private static void requireNothingMissing(
            Optional<Sourced<Money>> amount, Optional<Sourced<String>> purpose, Selection<RecipientRecord> recipient) {
        List<RequisiteField> missing = new ArrayList<>();
        if (amount.isEmpty()) {
            missing.add(RequisiteField.AMOUNT);
        }
        if (purpose.isEmpty()) {
            missing.add(RequisiteField.PURPOSE);
        }
        if (recipient instanceof Selection.Chosen<RecipientRecord>(RecipientRecord chosen)) {
            missing.addAll(chosen.missingFields());
        }
        if (!missing.isEmpty()) {
            throw new ApiException(PaymentErrorCode.PAYMENT_DETAILS_MISSING)
                    .withProperty(PaymentProcessorApi.PROBLEM_MISSING, missing);
        }
    }

    private static <T> void addClarification(List<PaymentClarification> clarifications, Selection<T> selection) {
        if (selection instanceof Selection.NeedsChoice<T>(PaymentClarification clarification)) {
            clarifications.add(clarification);
        }
    }

    private static <T> Optional<Sourced<T>> requested(@Nullable T value) {
        return Optional.ofNullable(value).map(present -> new Sourced<>(present, SourceRef.userRequest()));
    }

    private static <T> Optional<Sourced<T>> documented(@Nullable T value, SourceDocument document) {
        return Optional.ofNullable(value).map(present -> new Sourced<>(present, document.source()));
    }

    private static @Nullable String blankToNull(@Nullable String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
