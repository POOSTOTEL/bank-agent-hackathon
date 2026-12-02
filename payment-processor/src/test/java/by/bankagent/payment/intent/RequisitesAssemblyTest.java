package by.bankagent.payment.intent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.ClarificationKind;
import by.bankagent.contracts.payment.ClarificationOption;
import by.bankagent.contracts.payment.PaymentClarification;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.payment.PaymentProcessorErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RequisitesAssemblyTest {

    private static final long CLIENT = 2000000020L;
    private static final String MAIN = "BY23BPSB30121962750139330010";
    private static final String SECOND = "BY54BPSB30121692710539330020";
    private static final String USD_ACCOUNT = "BY71BPSB30121962750139330840";
    private static final String CLIENT_UNP = "791006979";
    private static final String BANK = "ОАО 'СБЕР БАНК' Г.МИНСК";
    private static final String BIC = "BPSBBY2X";

    private static final DirectoryEntry ALFA =
            new DirectoryEntry("CP-001", "ООО Альфа", "200000101", "BY02BPSB30121962750139330000", BANK, BIC);
    private static final DirectoryEntry ASTRA_FIRST =
            new DirectoryEntry("CP-007", "ООО АСТРА", "200000107", "BY86BPSB30121000000000000007", BANK, BIC);
    private static final DirectoryEntry ASTRA_SECOND = new DirectoryEntry(
            "CP-016", "ООО АСТРА", "200000107", "BY59BPSB30121000000000000016", "ОАО 'БЕЛАРУСБАНК'", "AKBBBY2X");
    private static final List<DirectoryEntry> DIRECTORY = List.of(ALFA, ASTRA_FIRST, ASTRA_SECOND);

    private static final long DOCUMENT_ID = 20095197L;
    private static final String REFERENCE = "IFT0000020095197";
    private static final SourceRef DOCUMENT_SOURCE = SourceRef.paymentDocument(DOCUMENT_ID, REFERENCE);
    private static final SourceRef PROFILE = SourceRef.clientProfile(CLIENT);
    private static final TechnicalRequisites TECHNICAL = new TechnicalRequisites("112", "1", "21", "1");

    @Test
    void repeatedPaymentTakesEverythingFromItsDocument() {
        AssembledRequisites assembled = assemble(byDocument(null, null, null, null), List.of(MAIN, SECOND),
                Optional.of(documentTo(ALFA.toRecipient().account(), MAIN)));

        assertThat(assembled.amount()).isEqualTo(Money.parse("1450.00"));
        assertThat(assembled.purpose()).isEqualTo("Арендная плата за ноябрь");
        assertThat(assembled.payerAccount()).isEqualTo(MAIN);
        assertThat(assembled.recipient()).isEqualTo(
                new PaymentRecipient("ООО Альфа", "200000101", "BY02BPSB30121962750139330000", BANK, BIC));
        assertThat(assembled.technical()).isEqualTo(TECHNICAL);
        assertThat(assembled.sources()).containsExactly(
                new RequisiteSource(RequisiteField.AMOUNT, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.PURPOSE, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.PAYER_ACCOUNT, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.RECIPIENT_NAME, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.RECIPIENT_UNP, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_NAME, DOCUMENT_SOURCE),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_BIC, DOCUMENT_SOURCE));
    }

    @Test
    void requestedAmountAndPurposeOverrideTheDocument() {
        AssembledRequisites assembled = assemble(
                byDocument(null, Money.parse("2000"), "  Оплата по счёту № 95  ", null), List.of(MAIN),
                Optional.of(documentTo(ALFA.account(), MAIN)));

        assertThat(assembled.amount()).isEqualTo(Money.parse("2000.00"));
        assertThat(assembled.purpose()).isEqualTo("Оплата по счёту № 95");
        assertThat(assembled.sources()).contains(
                new RequisiteSource(RequisiteField.AMOUNT, SourceRef.userRequest()),
                new RequisiteSource(RequisiteField.PURPOSE, SourceRef.userRequest()),
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, DOCUMENT_SOURCE));
    }

    @Test
    void blankRequestedPurposeFallsBackToTheDocument() {
        AssembledRequisites assembled = assemble(byDocument(null, null, "   ", null), List.of(MAIN),
                Optional.of(documentTo(ALFA.account(), MAIN)));

        assertThat(assembled.purpose()).isEqualTo("Арендная плата за ноябрь");
        assertThat(assembled.sources()).contains(new RequisiteSource(RequisiteField.PURPOSE, DOCUMENT_SOURCE));
    }

    @Test
    void paymentByDirectoryEntryTakesTheRecipientFromTheDirectory() {
        AssembledRequisites assembled = assemble(
                byCounterparty("CP-001", null, Money.parse("1500.00"), "Оплата по счёту № 95", null), List.of(MAIN),
                Optional.empty());

        SourceRef entry = SourceRef.counterparty("CP-001");
        assertThat(assembled.recipient()).isEqualTo(
                new PaymentRecipient("ООО Альфа", "200000101", "BY02BPSB30121962750139330000", BANK, BIC));
        assertThat(assembled.payerAccount()).isEqualTo(MAIN);
        assertThat(assembled.technical()).isEqualTo(TechnicalRequisites.ADAPTER_DEFAULTS);
        assertThat(assembled.sources()).containsExactly(
                new RequisiteSource(RequisiteField.AMOUNT, SourceRef.userRequest()),
                new RequisiteSource(RequisiteField.PURPOSE, SourceRef.userRequest()),
                new RequisiteSource(RequisiteField.PAYER_ACCOUNT, PROFILE),
                new RequisiteSource(RequisiteField.RECIPIENT_NAME, entry),
                new RequisiteSource(RequisiteField.RECIPIENT_UNP, entry),
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, entry),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_NAME, entry),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_BIC, entry));
    }

    @Test
    void counterpartyOfAnotherClientIsNotFound() {
        assertRefused(() -> assemble(byCounterparty("CP-099", null, Money.parse("10"), "Оплата", null), List.of(MAIN),
                Optional.empty()), PaymentErrorCode.COUNTERPARTY_NOT_FOUND);
    }

    @Test
    void severalRecipientAccountsNeedAChoice() {
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-007", null, Money.parse("10"), "Оплата", null), List.of(MAIN), Optional.empty()));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED);
        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.COUNTERPARTY_ACCOUNT, "counterpartyAccountChoice", List.of(
                        new ClarificationOption(ASTRA_FIRST.account(), SourceRef.counterparty("CP-007")),
                        new ClarificationOption(ASTRA_SECOND.account(), SourceRef.counterparty("CP-016")))));
    }

    @Test
    void chosenRecipientAccountSelectsItsDirectoryEntry() {
        AssembledRequisites assembled = assemble(
                byCounterparty("CP-007", ASTRA_SECOND.account(), Money.parse("10"), "Оплата", null), List.of(MAIN),
                Optional.empty());

        assertThat(assembled.recipient()).isEqualTo(new PaymentRecipient(
                "ООО АСТРА", "200000107", ASTRA_SECOND.account(), "ОАО 'БЕЛАРУСБАНК'", "AKBBBY2X"));
        assertThat(assembled.sources())
                .contains(new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, SourceRef.counterparty("CP-016")));
    }

    @Test
    void recipientAccountUnknownToTheBankIsAnsweredWithTheBankOptions() {
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-001", "BY11BPSB30120000000000000099", Money.parse("10"), "Оплата", null),
                List.of(MAIN), Optional.empty()));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED);
        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.COUNTERPARTY_ACCOUNT, "counterpartyAccountChoice",
                List.of(new ClarificationOption(ALFA.account(), SourceRef.counterparty("CP-001")))));
    }

    @Test
    void accountOfAnotherCounterpartyIsNotAcceptedAsAChoice() {
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-001", ASTRA_FIRST.account(), Money.parse("10"), "Оплата", null), List.of(MAIN),
                Optional.empty()));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED);
    }

    @Test
    void documentAccountAbsentFromTheDirectoryNeedsAChoice() {
        String oldAccount = "BY77BPSB30121000000000000001";

        ApiException refusal = refusalOf(() -> assemble(byDocument(null, null, null, null), List.of(MAIN),
                Optional.of(documentTo(oldAccount, MAIN))));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED);
        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.COUNTERPARTY_ACCOUNT_MISMATCH, "counterpartyAccountChoice", List.of(
                        new ClarificationOption(oldAccount, DOCUMENT_SOURCE),
                        new ClarificationOption(ALFA.account(), SourceRef.counterparty("CP-001")))));
    }

    @Test
    void mismatchIsResolvedInFavourOfTheDocumentWhenItsAccountIsChosen() {
        String oldAccount = "BY77BPSB30121000000000000001";

        AssembledRequisites assembled = assemble(byDocument(oldAccount, null, null, null), List.of(MAIN),
                Optional.of(documentTo(oldAccount, MAIN)));

        assertThat(assembled.recipient().account()).isEqualTo(oldAccount);
        assertThat(assembled.sources())
                .contains(new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, DOCUMENT_SOURCE));
    }

    @Test
    void mismatchIsResolvedInFavourOfTheDirectoryWhenItsAccountIsChosen() {
        AssembledRequisites assembled = assemble(byDocument(ALFA.account(), null, null, null), List.of(MAIN),
                Optional.of(documentTo("BY77BPSB30121000000000000001", MAIN)));

        assertThat(assembled.recipient()).isEqualTo(
                new PaymentRecipient("ООО Альфа", "200000101", ALFA.account(), BANK, BIC));
        assertThat(assembled.sources()).contains(
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, SourceRef.counterparty("CP-001")),
                new RequisiteSource(RequisiteField.AMOUNT, DOCUMENT_SOURCE));
    }

    @Test
    void recipientKnownOnlyFromHistoryIsRepeatedWithoutQuestions() {
        SourceDocument toTheta = new SourceDocument(DOCUMENT_ID, REFERENCE, Money.parse("300.00"), "BYN", "Оплата услуг",
                MAIN, new RecipientRecord("ООО Тета", "200000108", "BY40BPSB30121000000000000108", BANK, BIC,
                        DOCUMENT_SOURCE), TECHNICAL);

        AssembledRequisites assembled =
                assemble(byDocument(null, null, null, null), List.of(MAIN), Optional.of(toTheta));

        assertThat(assembled.recipient().name()).isEqualTo("ООО Тета");
        assertThat(assembled.recipient().account()).isEqualTo("BY40BPSB30121000000000000108");
    }

    @Test
    void documentAccountKnownToTheDirectoryIsRepeatedEvenWhenTheCounterpartyHasSeveral() {
        AssembledRequisites assembled = assemble(byDocument(null, null, null, null), List.of(MAIN),
                Optional.of(documentTo(ASTRA_SECOND, MAIN)));

        assertThat(assembled.recipient().account()).isEqualTo(ASTRA_SECOND.account());
    }

    @Test
    void severalClientAccountsNeedAChoiceWhenTheSourceNamesNone() {
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-001", null, Money.parse("10"), "Оплата", null), List.of(MAIN, SECOND),
                Optional.empty()));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED);
        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.PAYER_ACCOUNT, "payerAccount", List.of(
                        new ClarificationOption(MAIN, PROFILE), new ClarificationOption(SECOND, PROFILE))));
    }

    @Test
    void chosenPayerAccountMustBeTheClients() {
        AssembledRequisites accepted = assemble(
                byCounterparty("CP-001", null, Money.parse("10"), "Оплата", SECOND), List.of(MAIN, SECOND),
                Optional.empty());
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-001", null, Money.parse("10"), "Оплата", ALFA.account()), List.of(MAIN),
                Optional.empty()));

        assertThat(accepted.payerAccount()).isEqualTo(SECOND);
        assertThat(accepted.sources()).contains(new RequisiteSource(RequisiteField.PAYER_ACCOUNT, PROFILE));
        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.PAYER_ACCOUNT, "payerAccount", List.of(new ClarificationOption(MAIN, PROFILE))));
    }

    @Test
    void chosenPayerAccountOverridesTheDocument() {
        AssembledRequisites assembled = assemble(byDocument(null, null, null, SECOND), List.of(MAIN, SECOND),
                Optional.of(documentTo(ALFA.account(), MAIN)));

        assertThat(assembled.payerAccount()).isEqualTo(SECOND);
    }

    @Test
    void documentPayerAccountThatIsNoLongerTheClientsIsNotRepeated() {
        AssembledRequisites single = assemble(byDocument(null, null, null, null), List.of(SECOND),
                Optional.of(documentTo(ALFA.account(), MAIN)));
        ApiException several = refusalOf(() -> assemble(byDocument(null, null, null, null),
                List.of(SECOND, "BY99BPSB30121000000000000003"), Optional.of(documentTo(ALFA.account(), MAIN))));

        assertThat(single.payerAccount()).isEqualTo(SECOND);
        assertThat(single.sources()).contains(new RequisiteSource(RequisiteField.PAYER_ACCOUNT, PROFILE));
        assertThat(clarifications(several)).extracting(PaymentClarification::kind)
                .containsExactly(ClarificationKind.PAYER_ACCOUNT);
    }

    @Test
    void bothChoicesAreAskedAtOnce() {
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-007", null, Money.parse("10"), "Оплата", null), List.of(MAIN, SECOND),
                Optional.empty()));

        assertThat(clarifications(refusal)).extracting(PaymentClarification::kind)
                .containsExactly(ClarificationKind.COUNTERPARTY_ACCOUNT, ClarificationKind.PAYER_ACCOUNT);
    }

    @Test
    void clientWithoutAccountsCannotPay() {
        assertRefused(() -> assemble(byCounterparty("CP-001", null, Money.parse("10"), "Оплата", null), List.of(),
                Optional.empty()), PaymentProcessorErrorCode.CLIENT_HAS_NO_ACCOUNTS);
    }

    @Test
    void amountAndPurposeAreRequiredWhenTheSourceHasNone() {
        ApiException refusal = refusalOf(() -> assemble(byCounterparty("CP-001", null, null, null, null),
                List.of(MAIN), Optional.empty()));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_DETAILS_MISSING);
        assertThat(refusal.properties().get(PaymentProcessorApi.PROBLEM_MISSING))
                .isEqualTo(List.of(RequisiteField.AMOUNT, RequisiteField.PURPOSE));
    }

    @Test
    void onlyTheMissingDetailIsReported() {
        ApiException refusal = refusalOf(() -> assemble(
                byCounterparty("CP-001", null, Money.parse("10"), " ", null), List.of(MAIN), Optional.empty()));

        assertThat(refusal.properties().get(PaymentProcessorApi.PROBLEM_MISSING))
                .isEqualTo(List.of(RequisiteField.PURPOSE));
    }

    @Test
    void draftWithoutRequisitesCannotBeRepeated() {
        SourceDocument emptyDraft = new SourceDocument(DOCUMENT_ID, null, null, null, null, null,
                new RecipientRecord(null, null, null, null, null, SourceRef.paymentDocument(DOCUMENT_ID, null)),
                TechnicalRequisites.ADAPTER_DEFAULTS);

        ApiException refusal = refusalOf(() -> assemble(byDocument(null, Money.parse("10"), "Оплата", null),
                List.of(MAIN), Optional.of(emptyDraft)));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_DETAILS_MISSING);
        assertThat(refusal.properties().get(PaymentProcessorApi.PROBLEM_MISSING)).isEqualTo(List.of(
                RequisiteField.RECIPIENT_NAME, RequisiteField.RECIPIENT_UNP, RequisiteField.RECIPIENT_ACCOUNT,
                RequisiteField.RECIPIENT_BANK_NAME, RequisiteField.RECIPIENT_BANK_BIC));
    }

    @Test
    void directoryEntryWithoutBankRequisitesIsReportedAsIncomplete() {
        DirectoryEntry incomplete = new DirectoryEntry("CP-050", "ООО Лямбда", "200000150",
                "BY12BPSB30121000000000000150", null, " ");

        ApiException refusal = refusalOf(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-050", null, Money.parse("10"), "Оплата", null), own(List.of(MAIN)),
                List.of(incomplete), Optional.empty()));

        assertThat(refusal.properties().get(PaymentProcessorApi.PROBLEM_MISSING))
                .isEqualTo(List.of(RequisiteField.RECIPIENT_BANK_NAME, RequisiteField.RECIPIENT_BANK_BIC));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.01", "-150", "10.001", "0.005"})
    void amountMustBePositiveWithAtMostTwoFractionDigits(String amount) {
        assertRefused(() -> RequisitesAssembly.requireValidAmount(Money.parse(amount)),
                PaymentErrorCode.PAYMENT_AMOUNT_INVALID);
        assertRefused(() -> assemble(byCounterparty("CP-001", null, Money.parse(amount), "Оплата", null),
                List.of(MAIN), Optional.empty()), PaymentErrorCode.PAYMENT_AMOUNT_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "1", "10.5", "1250.00", "1250.000", "999999999.99"})
    void validAmountsAreAccepted(String amount) {
        RequisitesAssembly.requireValidAmount(Money.parse(amount));

        assertThat(assemble(byCounterparty("CP-001", null, Money.parse(amount), "Оплата", null), List.of(MAIN),
                Optional.empty()).amount()).isEqualTo(Money.parse(amount));
    }

    @Test
    void invalidAmountOfTheSourceDocumentIsRefused() {
        SourceDocument zeroAmount = new SourceDocument(DOCUMENT_ID, REFERENCE, Money.parse("0.00"), "BYN", "Оплата", MAIN,
                ALFA.toRecipient(), TECHNICAL);

        assertRefused(() -> assemble(byDocument(null, null, null, null), List.of(MAIN), Optional.of(zeroAmount)),
                PaymentErrorCode.PAYMENT_AMOUNT_INVALID);
    }

    @Test
    void statedCurrencyDebitsTheOnlyAccountInIt() {
        AssembledRequisites assembled = RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", null, "USD"),
                withCurrencies(MAIN, "BYN", USD_ACCOUNT, "USD"), DIRECTORY, Optional.empty());

        assertThat(assembled.payerAccount()).isEqualTo(USD_ACCOUNT);
        assertThat(assembled.sources()).contains(new RequisiteSource(RequisiteField.PAYER_ACCOUNT, PROFILE));
    }

    @Test
    void statedCurrencyNoAccountIsInIsRefusedWithTheCurrenciesOfTheAccounts() {
        ApiException refusal = refusalOf(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", null, "EUR"),
                withCurrencies(MAIN, "BYN", SECOND, "BYN", USD_ACCOUNT, "USD"), DIRECTORY, Optional.empty()));

        assertThat(refusal.errorCode()).isEqualTo(PaymentErrorCode.PAYMENT_CURRENCY_UNAVAILABLE);
        assertThat(refusal.properties().get(PaymentProcessorApi.PROBLEM_CURRENCY)).isEqualTo("EUR");
        assertThat(refusal.properties().get(PaymentProcessorApi.PROBLEM_ACCOUNT_CURRENCIES))
                .isEqualTo(List.of("BYN", "USD"));
    }

    @Test
    void severalAccountsInTheStatedCurrencyAreOfferedWithoutTheOthers() {
        ApiException refusal = refusalOf(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", null, "BYN"),
                withCurrencies(MAIN, "BYN", USD_ACCOUNT, "USD", SECOND, "BYN"), DIRECTORY, Optional.empty()));

        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.PAYER_ACCOUNT, "payerAccount", List.of(
                        new ClarificationOption(MAIN, PROFILE), new ClarificationOption(SECOND, PROFILE))));
    }

    @Test
    void chosenAccountInAnotherCurrencyIsNotDebitedInsteadTheAccountsInTheStatedOneAreOffered() {
        ApiException refusal = refusalOf(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", MAIN, "USD"),
                withCurrencies(MAIN, "BYN", USD_ACCOUNT, "USD"), DIRECTORY, Optional.empty()));

        assertThat(clarifications(refusal)).containsExactly(new PaymentClarification(
                ClarificationKind.PAYER_ACCOUNT, "payerAccount", List.of(new ClarificationOption(USD_ACCOUNT, PROFILE))));
    }

    @Test
    void accountWhoseCurrencyTheBankDidNotReturnIsNotDebitedForAStatedCurrency() {
        assertRefused(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", null, "BYN"),
                new ClientAccounts(CLIENT_UNP, List.of(MAIN), Map.of()), DIRECTORY, Optional.empty()),
                PaymentErrorCode.PAYMENT_CURRENCY_UNAVAILABLE);
    }

    @Test
    void unavailableBalanceIsReportedInsteadOfAMissingCurrencyWhenNoAccountIsKnownInIt() {
        ClientAccounts client = new ClientAccounts(CLIENT_UNP, List.of(MAIN, USD_ACCOUNT), Map.of(MAIN, "BYN"),
                Map.of(USD_ACCOUNT, CommonErrorCode.BANK_TIMEOUT));

        assertRefused(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", null, "USD"), client, DIRECTORY,
                Optional.empty()), CommonErrorCode.BANK_TIMEOUT);
    }

    @Test
    void unavailableBalanceDoesNotHideAnAccountKnownInTheStatedCurrency() {
        ClientAccounts client = new ClientAccounts(CLIENT_UNP, List.of(MAIN, USD_ACCOUNT), Map.of(USD_ACCOUNT, "USD"),
                Map.of(MAIN, CommonErrorCode.BANK_TIMEOUT));

        AssembledRequisites assembled = RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-001", null, Money.parse("100"), "Оплата", null, "USD"), client, DIRECTORY,
                Optional.empty());

        assertThat(assembled.payerAccount()).isEqualTo(USD_ACCOUNT);
    }

    @Test
    void repeatInTheCurrencyOfItsDocumentKeepsTheDocumentAccount() {
        AssembledRequisites assembled = RequisitesAssembly.assemble(CLIENT, byDocument(null, null, null, null, "BYN"),
                withCurrencies(MAIN, "BYN", SECOND, "BYN"), DIRECTORY, Optional.of(documentTo(ALFA.account(), MAIN)));

        assertThat(assembled.payerAccount()).isEqualTo(MAIN);
    }

    @Test
    void repeatInAnotherCurrencyDebitsTheAccountInThatCurrency() {
        AssembledRequisites assembled = RequisitesAssembly.assemble(CLIENT, byDocument(null, null, null, null, "USD"),
                withCurrencies(MAIN, "BYN", USD_ACCOUNT, "USD"), DIRECTORY,
                Optional.of(documentTo(ALFA.account(), MAIN)));

        assertThat(assembled.payerAccount()).isEqualTo(USD_ACCOUNT);
    }

    @Test
    void repeatInAnotherCurrencyWithoutAnAccountInItIsRefused() {
        assertRefused(() -> RequisitesAssembly.assemble(CLIENT, byDocument(null, null, null, null, "USD"),
                withCurrencies(MAIN, "BYN"), DIRECTORY, Optional.of(documentTo(ALFA.account(), MAIN))),
                PaymentErrorCode.PAYMENT_CURRENCY_UNAVAILABLE);
    }

    @Test
    void counterpartyWithTheClientsUnpIsTheClientItself() {
        DirectoryEntry self = new DirectoryEntry("CP-090", "ИП Васин", CLIENT_UNP, "BY12BPSB30121000000000000190", BANK,
                BIC);

        assertRefused(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-090", null, Money.parse("10"), "Перевод", null), own(List.of(MAIN, SECOND)),
                List.of(ALFA, self), Optional.empty()), PaymentErrorCode.OWN_ACCOUNT_TRANSFER_UNAVAILABLE);
    }

    @Test
    void counterpartyAccountThatIsTheClientsOwnIsRefused() {
        DirectoryEntry ownAccount = new DirectoryEntry("CP-091", "Собственный счёт", "200000191", SECOND, BANK, BIC);

        assertRefused(() -> RequisitesAssembly.assemble(CLIENT,
                byCounterparty("CP-091", null, Money.parse("10"), "Перевод", null), own(List.of(MAIN, SECOND)),
                List.of(ALFA, ownAccount), Optional.empty()), PaymentErrorCode.OWN_ACCOUNT_TRANSFER_UNAVAILABLE);
    }

    @Test
    void repeatOfATransferToAnOwnAccountIsRefused() {
        assertRefused(() -> assemble(byDocument(null, null, null, null), List.of(MAIN, SECOND),
                Optional.of(documentTo(SECOND, MAIN))), PaymentErrorCode.OWN_ACCOUNT_TRANSFER_UNAVAILABLE);
    }

    @Test
    void chosenRecipientAccountThatIsTheClientsOwnIsRefused() {
        assertRefused(() -> assemble(byCounterparty("CP-001", SECOND, Money.parse("10"), "Перевод", null),
                List.of(MAIN, SECOND), Optional.empty()), PaymentErrorCode.OWN_ACCOUNT_TRANSFER_UNAVAILABLE);
    }

    private static ClientAccounts own(List<String> accounts) {
        return new ClientAccounts(CLIENT_UNP, accounts, Map.of());
    }

    /** Accounts and their currencies, given in pairs. */
    private static ClientAccounts withCurrencies(String... accountsAndCurrencies) {
        List<String> accounts = new java.util.ArrayList<>();
        Map<String, String> currencies = new java.util.LinkedHashMap<>();
        for (int i = 0; i < accountsAndCurrencies.length; i += 2) {
            accounts.add(accountsAndCurrencies[i]);
            currencies.put(accountsAndCurrencies[i], accountsAndCurrencies[i + 1]);
        }
        return new ClientAccounts(CLIENT_UNP, accounts, currencies);
    }

    private static AssembledRequisites assemble(
            PreparePaymentRequest request, List<String> accounts, Optional<SourceDocument> document) {
        return RequisitesAssembly.assemble(CLIENT, request, own(accounts), DIRECTORY, document);
    }

    private static PreparePaymentRequest byDocument(
            @Nullable String accountChoice, @Nullable Money amount, @Nullable String purpose,
            @Nullable String payerAccount) {
        return byDocument(accountChoice, amount, purpose, payerAccount, null);
    }

    private static PreparePaymentRequest byDocument(
            @Nullable String accountChoice, @Nullable Money amount, @Nullable String purpose,
            @Nullable String payerAccount, @Nullable String currency) {
        return new PreparePaymentRequest(
                "chat-1", DOCUMENT_ID, null, accountChoice, amount, purpose, payerAccount, currency, null);
    }

    private static PreparePaymentRequest byCounterparty(
            String counterpartyId, @Nullable String accountChoice, @Nullable Money amount, @Nullable String purpose,
            @Nullable String payerAccount) {
        return byCounterparty(counterpartyId, accountChoice, amount, purpose, payerAccount, null);
    }

    private static PreparePaymentRequest byCounterparty(
            String counterpartyId, @Nullable String accountChoice, @Nullable Money amount, @Nullable String purpose,
            @Nullable String payerAccount, @Nullable String currency) {
        return new PreparePaymentRequest(
                "chat-1", null, counterpartyId, accountChoice, amount, purpose, payerAccount, currency, null);
    }

    private static SourceDocument documentTo(String recipientAccount, String payerAccount) {
        return new SourceDocument(DOCUMENT_ID, REFERENCE, Money.parse("1450.00"), "BYN", "Арендная плата за ноябрь",
                payerAccount, new RecipientRecord("ООО Альфа", "200000101", recipientAccount, BANK, BIC,
                        DOCUMENT_SOURCE), TECHNICAL);
    }

    private static SourceDocument documentTo(DirectoryEntry recipient, String payerAccount) {
        return new SourceDocument(DOCUMENT_ID, REFERENCE, Money.parse("1450.00"), "BYN", "Арендная плата за ноябрь",
                payerAccount, new RecipientRecord(recipient.name(), recipient.unp(), recipient.account(),
                        recipient.bankName(), recipient.bankBic(), DOCUMENT_SOURCE), TECHNICAL);
    }

    @SuppressWarnings("unchecked")
    private static List<PaymentClarification> clarifications(ApiException refusal) {
        return (List<PaymentClarification>) refusal.properties().get(PaymentProcessorApi.PROBLEM_CLARIFICATIONS);
    }

    private static void assertRefused(Runnable action, ErrorCode expected) {
        assertThat(refusalOf(action).errorCode()).isEqualTo(expected);
    }

    private static ApiException refusalOf(Runnable action) {
        Consumer<ApiException> noCheck = refusal -> {
        };
        return assertThatExceptionOfType(ApiException.class).isThrownBy(action::run).satisfies(noCheck).actual();
    }
}
