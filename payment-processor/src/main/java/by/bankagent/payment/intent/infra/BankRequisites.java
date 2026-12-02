package by.bankagent.payment.intent.infra;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.CreatePaymentDraftRequest;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.payment.intent.AccountFunds;
import by.bankagent.payment.intent.BankDraft;
import by.bankagent.payment.intent.ClientAccounts;
import by.bankagent.payment.intent.DirectoryEntry;
import by.bankagent.payment.intent.RecipientRecord;
import by.bankagent.payment.intent.SourceDocument;
import by.bankagent.payment.intent.TechnicalRequisites;
import by.bankagent.platform.error.ApiException;
import org.springframework.stereotype.Component;

/** Reads from the bank, through {@code bank-adapter}, everything a new payment is made of, and creates its draft. */
@Component
public class BankRequisites {

    private final BankAdapterClient bankAdapter;

    BankRequisites(BankAdapterClient bankAdapter) {
        this.bankAdapter = bankAdapter;
    }

    /** UNP and accounts of the client's bank profile, accounts in the bank's order, without their currencies. */
    public ClientAccounts clientAccounts(long clientId) {
        ClientProfile profile = bankAdapter.client(clientId);
        return new ClientAccounts(profile.unp(), profile.accounts(), Map.of());
    }

    /**
     * The client's accounts with the ISO 4217 code of each account whose balance the bank returns now, and the
     * bank's reason for each account whose balance it does not return.
     */
    public ClientAccounts withCurrencies(long clientId, ClientAccounts client) {
        BalancesResponse balances = bankAdapter.balances(clientId);
        Map<String, String> currencies = new LinkedHashMap<>();
        balances.balances().forEach(balance -> currencies.put(balance.account(), balance.currency()));
        Map<String, ErrorCode> unavailable = new LinkedHashMap<>();
        balances.unavailable().forEach(account -> unavailable.put(account.account(), account.reason()));
        return client.withCurrencies(currencies, unavailable);
    }

    public List<DirectoryEntry> counterpartyDirectory(long clientId) {
        return bankAdapter.counterparties(clientId).items().stream().map(BankRequisites::toEntry).toList();
    }

    public SourceDocument document(long clientId, long documentId) {
        Payment payment = bankAdapter.payment(clientId, documentId);
        SourceRef source = SourceRef.paymentDocument(payment.documentId(), payment.reference());
        return new SourceDocument(
                payment.documentId(), payment.reference(), payment.amount(), payment.currency(), payment.purpose(),
                payment.payerAccount(),
                new RecipientRecord(payment.recipientName(), payment.recipientUnp(), payment.recipientAccount(),
                        payment.recipientBankName(), payment.recipientBankBic(), source),
                new TechnicalRequisites(payment.recipientBankCountryCode(), payment.paymentType(),
                        payment.paymentUrgency(), payment.chargesType()));
    }

    /**
     * @throws ApiException with the bank's reason when the balance of the account is unavailable:
     *                      a payment is not prepared without knowing whether the money is there
     */
    public AccountFunds funds(long clientId, String account) {
        BalancesResponse balances = bankAdapter.balances(clientId);
        balances.unavailable().stream()
                .filter(unavailable -> unavailable.account().equals(account))
                .findFirst()
                .ifPresent(unavailable -> {
                    throw new ApiException(unavailable.reason());
                });
        return balances.balances().stream()
                .filter(balance -> balance.account().equals(account))
                .findFirst()
                .map(balance -> new AccountFunds(balance.account(), balance.currency(), balance.balance()))
                .orElseThrow(() -> new ApiException(CommonErrorCode.ACCOUNT_NOT_FOUND));
    }

    /**
     * @param intentId idempotency key of the draft: a repeated call creates no second document
     */
    public BankDraft createDraft(
            long clientId, UUID intentId, PaymentRequisites requisites, TechnicalRequisites technical) {
        Payment draft = bankAdapter.createDraft(clientId, intentId.toString(), new CreatePaymentDraftRequest(
                requisites.payerAccount(), requisites.amount(), requisites.purpose(), requisites.recipient(),
                technical.recipientBankCountryCode(), null, technical.paymentType(), technical.paymentUrgency(),
                technical.chargesType()));
        return new BankDraft(draft.documentId(), draft.status());
    }

    private static DirectoryEntry toEntry(Counterparty counterparty) {
        return new DirectoryEntry(counterparty.counterpartyId(), counterparty.name(), counterparty.unp(),
                counterparty.account(), counterparty.bankName(), counterparty.bankBic());
    }
}
