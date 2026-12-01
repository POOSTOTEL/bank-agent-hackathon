package by.bankagent.payment.intent;

import static by.bankagent.payment.support.Bank.ACCOUNT_MAIN;
import static by.bankagent.payment.support.Bank.ACCOUNT_SECOND;
import static by.bankagent.payment.support.Bank.ALFA;
import static by.bankagent.payment.support.Bank.ASTRA_FIRST;
import static by.bankagent.payment.support.Bank.ASTRA_SECOND;
import static by.bankagent.payment.support.Bank.BANK_USER;
import static by.bankagent.payment.support.Bank.CLIENT;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.PaymentWarningCode;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.payment.support.BankAdapterFake;
import by.bankagent.payment.support.MutableClock;
import by.bankagent.payment.support.PaymentApi;
import by.bankagent.payment.support.ServiceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class PaymentPreparationApiTest extends ServiceTest {

    private static final long SOURCE_DOCUMENT = 20095197L;
    private static final long DRAFT = 20095400L;
    private static final String CHAT = "chat-1";

    @BeforeEach
    void bankKnowsTheClient() {
        bank.hasClient(CLIENT, ACCOUNT_MAIN);
        bank.hasCounterparties(CLIENT, ALFA, ASTRA_FIRST, ASTRA_SECOND);
        bank.hasPayments(CLIENT, payment(SOURCE_DOCUMENT).build());
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "24950.00");
        bank.createsDraft(CLIENT, DRAFT);
    }

    @Test
    void preparesRepeatOfDocumentWithRequisitesReadFromTheBank() throws Exception {
        PaymentIntent intent = api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT));

        SourceRef document = SourceRef.paymentDocument(SOURCE_DOCUMENT, "IFT00000" + SOURCE_DOCUMENT);
        PaymentRequisites requisites = new PaymentRequisites(Money.parse("1450.00"), "BYN", "Оплата по договору № 12",
                ACCOUNT_MAIN, new PaymentRecipient(ALFA.name(), ALFA.unp(), ALFA.account(), ALFA.bankName(),
                        ALFA.bankBic()));
        assertThat(intent.clientId()).isEqualTo(CLIENT);
        assertThat(intent.chatId()).isEqualTo(CHAT);
        assertThat(intent.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(intent.closeReason()).isNull();
        assertThat(intent.requisites()).isEqualTo(requisites);
        assertThat(intent.requisitesHash()).isEqualTo(RequisitesHash.of(requisites));
        assertThat(intent.requisiteSources()).containsExactly(
                new RequisiteSource(RequisiteField.AMOUNT, document),
                new RequisiteSource(RequisiteField.PURPOSE, document),
                new RequisiteSource(RequisiteField.PAYER_ACCOUNT, document),
                new RequisiteSource(RequisiteField.RECIPIENT_NAME, document),
                new RequisiteSource(RequisiteField.RECIPIENT_UNP, document),
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, document),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_NAME, document),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_BIC, document));
        assertThat(intent.warnings()).isEmpty();
        assertThat(intent.documentId()).isEqualTo(DRAFT);
        assertThat(intent.documentStatus()).isEqualTo(PaymentStatus.READY_TO_SIGN);
        assertThat(intent.bankReference()).isNull();
        assertThat(intent.otpAttemptsLeft()).isEqualTo(3);
        assertThat(intent.createdAt()).isEqualTo(MutableClock.START);
        assertThat(intent.expiresAt()).isEqualTo(MutableClock.START.plus(Duration.ofMinutes(5)));
        assertThat(intent.closedAt()).isNull();
        assertThat(api.current(intent.intentId(), CLIENT)).isEqualTo(intent);
    }

    @Test
    void createsTheBankDraftOnceWithTheIntentIdAsIdempotencyKeyAndSignsNothing() throws Exception {
        PaymentIntent intent = api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT));

        assertThat(bank.requests(postRequestedFor(urlPathEqualTo("/internal/v1/clients/" + CLIENT + "/payment-drafts"))
                .withHeader(HeaderNames.IDEMPOTENCY_KEY, equalTo(intent.intentId()))
                .withHeader(HeaderNames.USER_ID, equalTo(Long.toString(BANK_USER)))
                .withRequestBody(equalToJson("""
                        {
                          "payerAccount": "BY23BPSB30121962750139330010",
                          "amount": "1450.00",
                          "purpose": "Оплата по договору № 12",
                          "recipient": {
                            "name": "ООО Альфа",
                            "unp": "200000101",
                            "account": "BY02BPSB30121962750139330000",
                            "bankName": "ОАО 'СБЕР БАНК' Г.МИНСК",
                            "bankBic": "BPSBBY2X"
                          },
                          "recipientBankCountryCode": "112",
                          "documentNumber": null,
                          "paymentType": "1",
                          "paymentUrgency": "21",
                          "chargesType": "1"
                        }
                        """)))).hasSize(1);
        assertThat(bank.draftRequests()).hasSize(1);
        assertThat(bank.signatureRequests()).isEmpty();
    }

    @Test
    void journalsThePreparedIntent() throws Exception {
        PaymentIntent intent = api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT));

        assertThat(audit.types())
                .containsExactly(AuditEventType.PAYMENT_DRAFT_PREPARED, AuditEventType.CONFIRMATION_REQUESTED);
        assertThat(audit.events()).allSatisfy(event -> {
            assertThat(event.clientId()).isEqualTo(CLIENT);
            assertThat(event.userId()).isEqualTo(BANK_USER);
            assertThat(event.chatId()).isEqualTo(CHAT);
            assertThat(event.occurredAt()).isEqualTo(MutableClock.START);
            assertThat(event.payload()).isEqualTo(PaymentEventPayload.of(intent));
        });
        assertThat(transitions(intent.intentId())).containsExactly("null>AWAITING_CONFIRMATION:null:" + BANK_USER);
    }

    @Test
    void preparesPaymentToDirectoryEntryWithAmountAndPurposeOfTheRequest() throws Exception {
        PaymentIntent intent = api.prepared(CLIENT, new PreparePaymentRequest(
                CHAT, null, "CP-001", null, Money.parse("1500"), "Оплата по счёту № 95", null));

        SourceRef entry = SourceRef.counterparty("CP-001");
        assertThat(intent.requisites()).isEqualTo(new PaymentRequisites(Money.parse("1500.00"), "BYN",
                "Оплата по счёту № 95", ACCOUNT_MAIN, new PaymentRecipient(ALFA.name(), ALFA.unp(), ALFA.account(),
                        ALFA.bankName(), ALFA.bankBic())));
        assertThat(intent.requisiteSources()).contains(
                new RequisiteSource(RequisiteField.AMOUNT, SourceRef.userRequest()),
                new RequisiteSource(RequisiteField.PURPOSE, SourceRef.userRequest()),
                new RequisiteSource(RequisiteField.PAYER_ACCOUNT, SourceRef.clientProfile(CLIENT)),
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, entry),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_BIC, entry));
        assertThat(bank.draftRequests()).singleElement().satisfies(draft -> {
            assertThat(json.readTree(draft.getBodyAsString()).get("amount").asString()).isEqualTo("1500.00");
            assertThat(json.readTree(draft.getBodyAsString()).get("paymentType").isNull()).isTrue();
        });
    }

    @Test
    void asksToChooseTheRecipientAccountAndCreatesNothing() throws Exception {
        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, null, "CP-007", null, Money.parse("10"), "Оплата", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_CLARIFICATION_REQUIRED"))
                .andExpect(jsonPath("$.detail")
                        .value("Нужно уточнение: выберите один из вариантов, полученных из банка."))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.clarifications", hasSize(1)))
                .andExpect(jsonPath("$.clarifications[0].kind").value("COUNTERPARTY_ACCOUNT"))
                .andExpect(jsonPath("$.clarifications[0].parameter").value("counterpartyAccountChoice"))
                .andExpect(jsonPath("$.clarifications[0].options[*].value")
                        .value(contains(ASTRA_FIRST.account(), ASTRA_SECOND.account())))
                .andExpect(jsonPath("$.clarifications[0].options[*].source.entityId")
                        .value(contains("CP-007", "CP-016")));

        assertNothingCreated();
    }

    @Test
    void preparesPaymentToTheChosenRecipientAccount() throws Exception {
        PaymentIntent intent = api.prepared(CLIENT, new PreparePaymentRequest(
                CHAT, null, "CP-007", ASTRA_SECOND.account(), Money.parse("10"), "Оплата", null));

        assertThat(intent.requisites().recipient()).isEqualTo(new PaymentRecipient(ASTRA_SECOND.name(),
                ASTRA_SECOND.unp(), ASTRA_SECOND.account(), ASTRA_SECOND.bankName(), ASTRA_SECOND.bankBic()));
    }

    @Test
    void asksToChooseThePayerAccountWhenTheClientHasSeveral() throws Exception {
        bank.hasClient(CLIENT, ACCOUNT_MAIN, ACCOUNT_SECOND);

        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, null, "CP-001", null, Money.parse("10"), "Оплата", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_CLARIFICATION_REQUIRED"))
                .andExpect(jsonPath("$.clarifications[0].kind").value("PAYER_ACCOUNT"))
                .andExpect(jsonPath("$.clarifications[0].parameter").value("payerAccount"))
                .andExpect(jsonPath("$.clarifications[0].options[*].value")
                        .value(contains(ACCOUNT_MAIN, ACCOUNT_SECOND)));

        assertNothingCreated();
    }

    @Test
    void asksWhichAccountIsRightWhenTheDocumentAndTheDirectoryDisagree() throws Exception {
        bank.hasPayments(CLIENT, payment(SOURCE_DOCUMENT).recipientAccount("BY77BPSB30121000000000000001").build());

        api.prepare(CLIENT, repeatOf(SOURCE_DOCUMENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.clarifications[0].kind").value("COUNTERPARTY_ACCOUNT_MISMATCH"))
                .andExpect(jsonPath("$.clarifications[0].options[*].value")
                        .value(contains("BY77BPSB30121000000000000001", ALFA.account())))
                .andExpect(jsonPath("$.clarifications[0].options[0].source.type").value("PAYMENT_DOCUMENT"))
                .andExpect(jsonPath("$.clarifications[0].options[1].source.type").value("COUNTERPARTY_DIRECTORY"));

        assertNothingCreated();
    }

    @Test
    void warnsAboutInsufficientFundsWithExactAmounts() throws Exception {
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "18.00");

        PaymentIntent intent = api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT));

        assertThat(intent.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(intent.warnings()).containsExactly(new PaymentWarning(PaymentWarningCode.INSUFFICIENT_FUNDS,
                "На счёте BY23BPSB30121962750139330010 недостаточно средств: доступно 18.00 BYN, "
                        + "требуется 1450.00 BYN, не хватает 1432.00 BYN.",
                Money.parse("18.00"), Money.parse("1450.00"), Money.parse("1432.00")));
        assertThat(api.current(intent.intentId(), CLIENT).warnings()).isEqualTo(intent.warnings());
    }

    @Test
    void doesNotWarnWhenTheBalanceCoversTheAmountExactly() throws Exception {
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "1450.00");

        assertThat(api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT)).warnings()).isEmpty();
    }

    @Test
    void warnsWhenOneKopeckIsMissing() throws Exception {
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "1449.99");

        assertThat(api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT)).warnings())
                .singleElement()
                .satisfies(warning -> assertThat(warning.shortfall()).isEqualTo(Money.parse("0.01")));
    }

    @Test
    void writesTheWarningInTheLanguageOfTheRequest() throws Exception {
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "18.00");

        mockMvc.perform(PaymentApi.asUser(CLIENT,
                                post(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS, CLIENT))
                        .header(HeaderNames.ACCEPT_LANGUAGE, "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(repeatOf(SOURCE_DOCUMENT))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings[0].message").value("Account BY23BPSB30121962750139330010 has "
                        + "insufficient funds: 18.00 BYN available, 1450.00 BYN required, 1432.00 BYN short."));
    }

    @Test
    void newIntentSupersedesTheOneWaitingInTheSameChat() throws Exception {
        PaymentIntent first = api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT));
        PaymentIntent otherChat = api.prepared(CLIENT, new PreparePaymentRequest(
                "chat-2", SOURCE_DOCUMENT, null, null, null, null, null));
        audit.clear();
        clock.advance(Duration.ofSeconds(30));

        PaymentIntent second = api.prepared(CLIENT, repeatOf(SOURCE_DOCUMENT));

        PaymentIntent superseded = api.current(first.intentId(), CLIENT);
        assertThat(superseded.status()).isEqualTo(PaymentIntentStatus.CANCELLED);
        assertThat(superseded.closeReason()).isEqualTo(PaymentIntentCloseReason.SUPERSEDED);
        assertThat(superseded.closedAt()).isEqualTo(MutableClock.START.plusSeconds(30));
        assertThat(api.current(second.intentId(), CLIENT).status())
                .isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(api.current(otherChat.intentId(), CLIENT).status())
                .isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(audit.events()).extracting(AuditEvent::type, event -> ((PaymentEventPayload) event.payload()).intentId())
                .containsExactly(
                        tuple(AuditEventType.PAYMENT_CANCELLED, first.intentId()),
                        tuple(AuditEventType.PAYMENT_DRAFT_PREPARED, second.intentId()),
                        tuple(AuditEventType.CONFIRMATION_REQUESTED, second.intentId()));
        assertThat(transitions(first.intentId())).containsExactly(
                "null>AWAITING_CONFIRMATION:null:" + BANK_USER,
                "AWAITING_CONFIRMATION>CANCELLED:SUPERSEDED:" + BANK_USER);
        assertThat(bank.signatureRequests()).isEmpty();
    }

    @Test
    void refusesRequestWithoutSourceOrWithBothSources() throws Exception {
        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, null, null, null, Money.parse("10"), "Оплата", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_SOURCE_INVALID"));
        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, SOURCE_DOCUMENT, "CP-001", null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_SOURCE_INVALID"));

        assertThat(NEIGHBOURS.getAllServeEvents()).isEmpty();
    }

    @Test
    void refusesNegativeAmountBeforeAskingTheBank() throws Exception {
        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, SOURCE_DOCUMENT, null, null, Money.parse("-150"), null,
                        null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_AMOUNT_INVALID"))
                .andExpect(jsonPath("$.detail").value("Сумма платежа должна быть больше нуля и содержать не более "
                        + "двух знаков после запятой. Укажите сумму заново."));

        assertThat(NEIGHBOURS.getAllServeEvents()).isEmpty();
    }

    @Test
    void reportsWhichDetailsTheCallerHasToSupply() throws Exception {
        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, null, "CP-001", null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PAYMENT_DETAILS_MISSING"))
                .andExpect(jsonPath("$.missing").value(contains("AMOUNT", "PURPOSE")));

        assertNothingCreated();
    }

    @Test
    void refusesCounterpartyThatIsNotInTheClientsDirectory() throws Exception {
        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, null, "CP-004", null, Money.parse("10"), "Оплата", null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COUNTERPARTY_NOT_FOUND"));

        assertNothingCreated();
    }

    @Test
    void refusesClientWithoutAccounts() throws Exception {
        bank.hasClient(CLIENT);

        api.prepare(CLIENT, new PreparePaymentRequest(CHAT, null, "CP-001", null, Money.parse("10"), "Оплата", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CLIENT_HAS_NO_ACCOUNTS"))
                .andExpect(jsonPath("$.detail").value("У клиента нет счетов, с которых можно списать платёж."));

        assertNothingCreated();
    }

    @Test
    void passesOnTheBankErrorForAnUnknownDocument() throws Exception {
        bank.failsOn(get(urlPathEqualTo("/internal/v1/clients/" + CLIENT + "/payments/404")),
                CommonErrorCode.DOCUMENT_NOT_FOUND);

        api.prepare(CLIENT, repeatOf(404))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Текст ошибки DOCUMENT_NOT_FOUND"));

        assertNothingCreated();
    }

    @Test
    void opensNoIntentWhenTheBankRefusesTheDraft() throws Exception {
        bank.failsOn(BankAdapterFake.draftOf(CLIENT), CommonErrorCode.REQUISITE_INVALID);

        api.prepare(CLIENT, repeatOf(SOURCE_DOCUMENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REQUISITE_INVALID"));

        assertThat(intentCount()).isZero();
        assertThat(audit.events()).isEmpty();
    }

    @Test
    void opensNoIntentWhenTheBalanceOfThePayerAccountIsUnavailable() throws Exception {
        bank.hasUnavailableBalance(CLIENT, ACCOUNT_MAIN, CommonErrorCode.BANK_TIMEOUT);

        api.prepare(CLIENT, repeatOf(SOURCE_DOCUMENT))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("BANK_TIMEOUT"))
                .andExpect(jsonPath("$.retryable").value(true));

        assertNothingCreated();
    }

    @Test
    void refusesCallWithoutTheBankUser() throws Exception {
        mockMvc.perform(post(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS, CLIENT)
                        .header(HeaderNames.CLIENT_ID, CLIENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(repeatOf(SOURCE_DOCUMENT))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(NEIGHBOURS.getAllServeEvents()).isEmpty();
    }

    @Test
    void refusesChatIdThatCannotBeJournalled() throws Exception {
        api.prepare(CLIENT, new PreparePaymentRequest("chat 1\n", SOURCE_DOCUMENT, null, null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("chatId"));
        api.prepare(CLIENT, new PreparePaymentRequest(" ", SOURCE_DOCUMENT, null, null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("chatId"));

        assertThat(NEIGHBOURS.getAllServeEvents()).isEmpty();
    }

    private static PreparePaymentRequest repeatOf(long documentId) {
        return new PreparePaymentRequest(CHAT, documentId, null, null, null, null, null);
    }

    private void assertNothingCreated() {
        assertThat(bank.draftRequests()).isEmpty();
        assertThat(bank.signatureRequests()).isEmpty();
        assertThat(intentCount()).isZero();
        assertThat(audit.events()).isEmpty();
    }

    private long intentCount() {
        return jdbc.sql("SELECT count(*) FROM payment_intent").query(Long.class).single();
    }

    private List<String> transitions(String intentId) {
        return jdbc.sql("""
                        SELECT coalesce(from_status, 'null') || '>' || to_status || ':' || coalesce(close_reason, 'null')
                               || ':' || coalesce(user_id::text, 'null')
                          FROM payment_intent_event
                         WHERE intent_id = CAST(:intentId AS uuid)
                         ORDER BY id
                        """)
                .param("intentId", intentId)
                .query(String.class)
                .list();
    }
}
