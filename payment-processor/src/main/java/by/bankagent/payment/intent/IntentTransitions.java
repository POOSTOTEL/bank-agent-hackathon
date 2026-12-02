package by.bankagent.payment.intent;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.payment.intent.infra.IntentRepository;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every change of an intent's state. Each method is one transaction: it locks the intent's row, lets
 * {@link Intent} decide whether the change is allowed, stores the result and journals it. No method
 * calls another service, so no transaction waits for the bank.
 */
@Service
public class IntentTransitions {

    private static final Logger log = LoggerFactory.getLogger(IntentTransitions.class);

    private final IntentRepository repository;
    private final IntentJournal journal;
    private final IntentClock clock;
    private final IntentProperties properties;

    IntentTransitions(
            IntentRepository repository, IntentJournal journal, IntentClock clock, IntentProperties properties) {
        this.repository = repository;
        this.journal = journal;
        this.clock = clock;
        this.properties = properties;
    }

    /**
     * Stores a new intent; the intent the chat was waiting on, if any, is cancelled as superseded.
     *
     * @param turn the dialog turn the intent is prepared in; null outside a turn
     */
    @Transactional
    public Intent open(Intent fresh, @Nullable PreparationTurn turn) {
        Instant now = clock.now();
        repository.lockAwaitingConfirmation(fresh.clientId(), fresh.chatId()).ifPresent(previous -> {
            requireNoSignatureInProgress(previous, now);
            Intent superseded = previous.intent().supersede(now);
            repository.save(superseded);
            journal.closed(previous.intent(), superseded, now);
            log.info("Intent {} superseded by {}", superseded.id(), fresh.id());
        });
        repository.insert(fresh, turn);
        journal.opened(fresh);
        log.info("Intent {} awaits confirmation until {}", fresh.id(), fresh.expiresAt());
        return fresh;
    }

    /**
     * Closes the intent as expired when its deadline has passed and no signature is in flight.
     *
     * @return the intent as it is after the call
     */
    @Transactional
    public Intent expireIfOverdue(UUID id) {
        Instant now = clock.now();
        IntentRecord locked = lock(id);
        Intent intent = locked.intent();
        if (!intent.isOverdue(now) || locked.signatureInProgress(now, properties.signatureClaimTimeout())) {
            return intent;
        }
        Intent expired = intent.expire(now);
        repository.save(expired);
        journal.closed(intent, expired, now);
        log.info("Intent {} expired", id);
        return expired;
    }

    /** A repeated cancellation returns the already cancelled intent. */
    @Transactional
    public Intent cancelByUser(UUID id) {
        Instant now = clock.now();
        IntentRecord locked = lock(id);
        Intent intent = locked.intent();
        if (intent.status() == PaymentIntentStatus.CANCELLED) {
            return intent;
        }
        requireNoSignatureInProgress(locked, now);
        Intent cancelled = intent.cancelByUser(now);
        repository.save(cancelled);
        journal.closed(intent, cancelled, now);
        log.info("Intent {} cancelled by the user", id);
        return cancelled;
    }

    /**
     * Reserves the intent for one signature call, so that concurrent confirmations sign the document once.
     *
     * @return the confirmed intent when this very confirmation has already succeeded; empty when the
     *         caller holds the claim and must sign, then report the outcome through this class
     */
    @Transactional
    public Optional<Intent> claimSignature(UUID id, String shownRequisitesHash) {
        Instant now = clock.now();
        IntentRecord locked = lock(id);
        Intent intent = locked.intent();
        if (intent.isConfirmedWith(shownRequisitesHash)) {
            return Optional.of(intent);
        }
        intent.requireConfirmable(now, shownRequisitesHash);
        requireNoSignatureInProgress(locked, now);
        repository.claimSignature(id, now);
        return Optional.empty();
    }

    /** The signature call ended without an answer from the bank: the intent may be confirmed again. */
    @Transactional
    public void releaseSignatureClaim(UUID id) {
        repository.releaseSignatureClaim(id);
    }

    @Transactional
    public Intent confirm(UUID id, PaymentStatus signedDocumentStatus, @Nullable String bankReference) {
        Instant now = clock.now();
        Intent intent = lock(id).intent();
        Intent confirmed = intent.confirm(signedDocumentStatus, bankReference, now);
        repository.save(confirmed);
        journal.closed(intent, confirmed, now);
        log.info("Intent {} confirmed, document {} is {}", id, confirmed.documentId(), signedDocumentStatus);
        return confirmed;
    }

    /** Spends one OTP attempt; the intent fails when it was the last one. */
    @Transactional
    public Intent registerWrongOtp(UUID id) {
        Instant now = clock.now();
        Intent intent = lock(id).intent();
        Intent after = intent.registerWrongOtp(now);
        repository.save(after);
        if (!after.isAwaitingConfirmation()) {
            journal.closed(intent, after, now);
            log.info("Intent {} failed: OTP attempts exhausted", id);
        }
        return after;
    }

    @Transactional
    public Intent rejectByBank(UUID id) {
        Instant now = clock.now();
        Intent intent = lock(id).intent();
        Intent rejected = intent.rejectByBank(now);
        repository.save(rejected);
        journal.closed(intent, rejected, now);
        log.info("Intent {} failed: the bank refused to sign document {}", id, rejected.documentId());
        return rejected;
    }

    private IntentRecord lock(UUID id) {
        return repository.lock(id).orElseThrow(() -> new ApiException(PaymentErrorCode.INTENT_NOT_FOUND));
    }

    private void requireNoSignatureInProgress(IntentRecord locked, Instant now) {
        locked.requireNoSignatureInProgress(now, properties.signatureClaimTimeout());
    }
}
