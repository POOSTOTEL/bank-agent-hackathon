package by.bankagent.bankadapter.payment;

import by.bankagent.bankadapter.bank.BankGateway;
import by.bankagent.contracts.bankadapter.Payment;
import org.springframework.stereotype.Service;

@Service
class PaymentSignatureService {

    private final BankGateway bank;
    private final PaymentDocumentMapper mapper;

    PaymentSignatureService(BankGateway bank, PaymentDocumentMapper mapper) {
        this.bank = bank;
        this.mapper = mapper;
    }

    /**
     * Signs the document with a one-time password and sends it to the bank for execution.
     *
     * @param userId         bank user recorded as the signer
     * @param idempotencyKey key of the caller: a repeated call does not sign twice
     */
    Payment sign(long clientId, long documentId, long userId, String idempotencyKey, String otp) {
        return mapper.toPayment(bank.sign(clientId, documentId, userId, otp, idempotencyKey));
    }
}
