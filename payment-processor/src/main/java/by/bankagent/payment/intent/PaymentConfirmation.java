package by.bankagent.payment.intent;

import java.util.Optional;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.SignPaymentRequest;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.payment.intent.infra.SignatureClient;
import by.bankagent.platform.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Confirmation of a prepared payment with the user's OTP: the only place in the service that signs a
 * bank document. It is reached only through the confirmation endpoint, which the UI calls from the OTP dialog.
 */
@Service
public class PaymentConfirmation {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfirmation.class);

    private final PaymentIntents intents;
    private final IntentTransitions transitions;
    private final IntentJournal journal;
    private final SignatureClient signatureClient;

    PaymentConfirmation(
            PaymentIntents intents, IntentTransitions transitions, IntentJournal journal,
            SignatureClient signatureClient) {
        this.intents = intents;
        this.transitions = transitions;
        this.journal = journal;
        this.signatureClient = signatureClient;
    }

    /**
     * @param clientId            client the caller acts for; must own the intent
     * @param shownRequisitesHash hash of the requisites the user saw when entering the code
     * @return the confirmed intent; a repeated confirmation returns it without signing again
     */
    public Intent confirm(UUID intentId, long clientId, String otp, String shownRequisitesHash) {
        BankUser.requirePresent();
        Intent intent = intents.current(intentId, clientId);
        Optional<Intent> alreadyConfirmed = transitions.claimSignature(intentId, shownRequisitesHash);
        if (alreadyConfirmed.isPresent()) {
            return alreadyConfirmed.get();
        }
        Payment signed;
        try {
            // The intent id is the idempotency key: a repeat after a lost answer cannot sign a second time.
            signed = signatureClient.sign(
                    intent.clientId(), intent.documentId(), intentId.toString(), new SignPaymentRequest(otp));
        } catch (ApiException failure) {
            throw afterRefusedSignature(intentId, failure);
        } catch (RuntimeException failure) {
            transitions.releaseSignatureClaim(intentId);
            throw failure;
        }
        return transitions.confirm(intentId, signed.status(), signed.reference());
    }

    private ApiException afterRefusedSignature(UUID intentId, ApiException failure) {
        if (failure.hasCode(CommonErrorCode.SIGNATURE_REJECTED)) {
            Intent after = transitions.registerWrongOtp(intentId);
            ApiException wrongOtp = new ApiException(PaymentErrorCode.OTP_INVALID, after.otpAttemptsLeft())
                    .withProperty(PaymentProcessorApi.PROBLEM_ATTEMPTS_LEFT, after.otpAttemptsLeft());
            if (!after.isAwaitingConfirmation()) {
                journal.confirmationFailed(after, wrongOtp);
            }
            return wrongOtp;
        }
        if (failure.errorCode().retryable()) {
            log.warn("Signature of intent {} got no answer from the bank: {}", intentId, failure.errorCode().code());
            transitions.releaseSignatureClaim(intentId);
            return failure;
        }
        journal.confirmationFailed(transitions.rejectByBank(intentId), failure);
        return failure;
    }
}
