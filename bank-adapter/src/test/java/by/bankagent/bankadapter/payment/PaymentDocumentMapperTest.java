package by.bankagent.bankadapter.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.bankadapter.bank.BankAttribute;
import by.bankagent.bankadapter.bank.BankDocument;
import by.bankagent.bankadapter.support.CapturedLog;
import by.bankagent.bankadapter.support.TestSettings;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaymentDocumentMapperTest {

    private static final long DOCUMENT_ID = 20095197L;
    private static final long CREATOR_ID = 30700047L;

    private final PaymentDocumentMapper mapper =
            new PaymentDocumentMapper(new PaymentStatusCodes(TestSettings.PROPERTIES), TestSettings.PROPERTIES);
    private final CapturedLog log = CapturedLog.of(PaymentDocumentMapper.class);

    @AfterEach
    void stopCapturingLog() {
        log.close();
    }

    @Test
    void typesEveryRequisiteOfAnExecutedPayment() {
        Payment payment = mapper.toPayment(document(17041, null, true, executedRequisites()));

        assertThat(payment).isEqualTo(new Payment(
                DOCUMENT_ID,
                PaymentStatus.EXECUTED,
                null,
                LocalDate.of(2026, 6, 4),
                "2026001",
                new Money(new BigDecimal("1450.00")),
                "BYN",
                "Арендная плата за июнь 2026 г.",
                "BY23BPSB30121962750139330010",
                "791006979",
                "ООО Бизнес-центр Меридиан",
                "200000116",
                "BY42BPSB30121962750139500000",
                "ОАО 'СБЕР БАНК' Г.МИНСК",
                "BPSBBY2X",
                "112",
                "1",
                "21",
                "1",
                "IFT0000020095197",
                Instant.parse("2026-06-04T13:22:14Z"),
                Instant.parse("2026-06-04T13:25:13Z"),
                true,
                CREATOR_ID));
        assertThat(log.warnings()).isEmpty();
    }

    @Test
    void keepsTheAmountExactlyAsTheBankWroteIt() {
        Payment payment = mapper.toPayment(document(17041, null, false,
                List.of(new BankAttribute("COMMON_COLUMNS_AMOUNT", "0.10"))));

        assertThat(payment.amount()).isNotNull();
        assertThat(payment.amount().toString()).isEqualTo("0.10");
        assertThat(payment.amount().amount()).isEqualByComparingTo(new BigDecimal("0.1"));
    }

    @Test
    void leavesUnfilledRequisitesOfADraftEmpty() {
        BankDocument draft = document(17001, "Не заполнены обязательные реквизиты: COMMON_COLUMNS_AMOUNT", false,
                List.of(
                        new BankAttribute("COMMON_COLUMNS_CUSTOMER_UNP", "791006979"),
                        new BankAttribute("COMMON_COLUMNS_CONTRAGENT", "ООО Гамма"),
                        new BankAttribute("PAYMENT_PURPOSE", null),
                        new BankAttribute("COMMON_COLUMNS_DOC_NUMBER", "")));

        Payment payment = mapper.toPayment(draft);

        assertThat(payment.status()).isEqualTo(PaymentStatus.DRAFT);
        assertThat(payment.statusDescription())
                .isEqualTo("Не заполнены обязательные реквизиты: COMMON_COLUMNS_AMOUNT");
        assertThat(payment.payerUnp()).isEqualTo("791006979");
        assertThat(payment.recipientName()).isEqualTo("ООО Гамма");
        assertThat(payment.amount()).isNull();
        assertThat(payment.purpose()).isNull();
        assertThat(payment.documentNumber()).isNull();
        assertThat(payment.documentDate()).isNull();
        assertThat(payment.currency()).isNull();
        assertThat(payment.reference()).isNull();
        assertThat(payment.receivedAt()).isNull();
        assertThat(payment.executedAt()).isNull();
        assertThat(payment.favorite()).isFalse();
        assertThat(log.warnings()).isEmpty();
    }

    @Test
    void typesADocumentWithoutTheAttributeArray() {
        Payment payment = mapper.toPayment(document(17001, null, false, null));

        assertThat(payment.documentId()).isEqualTo(DOCUMENT_ID);
        assertThat(payment.amount()).isNull();
        assertThat(payment.createdByUserId()).isEqualTo(CREATOR_ID);
    }

    @Test
    void reportsAnAttributeItDoesNotKnowInTheLog() {
        List<BankAttribute> requisites = new ArrayList<>(executedRequisites());
        requisites.add(new BankAttribute("BUDGET_PAYMENT_CODE", "04730"));

        Payment payment = mapper.toPayment(document(17041, null, false, requisites));

        assertThat(payment.recipientUnp()).isEqualTo("200000116");
        assertThat(log.warnings()).containsExactly(
                "Document 20095197 has an unknown attribute BUDGET_PAYMENT_CODE; its value is not passed on");
    }

    @ParameterizedTest
    @CsvSource({
            "COMMON_COLUMNS_AMOUNT,                 '1 450,00'",
            "COMMON_COLUMNS_DOC_DATE,               2026-06-04",
            "COMMON_COLUMNS_DOC_DATE,               31.02.2026",
            "COMMON_COLUMNS_DATE_RECEIVED,          04.06.2026",
            "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE, 000",
    })
    void leavesAMalformedValueEmptyAndReportsIt(String attribute, String value) {
        Payment payment = mapper.toPayment(document(17041, null, false,
                List.of(new BankAttribute(attribute, value), new BankAttribute("PAYMENT_PURPOSE", "Оплата"))));

        assertThat(payment.amount()).isNull();
        assertThat(payment.documentDate()).isNull();
        assertThat(payment.receivedAt()).isNull();
        assertThat(payment.currency()).isNull();
        assertThat(payment.purpose()).isEqualTo("Оплата");
        assertThat(log.warnings()).containsExactly(
                "Document 20095197 has a malformed value of " + attribute + "; the requisite is left empty");
    }

    @ParameterizedTest
    @CsvSource({
            "17001, DRAFT",
            "17010, READY_TO_SIGN",
            "17015, AWAITING_SECOND_SIGNATURE",
            "17020, ACCEPTED",
            "17041, EXECUTED",
            "17050, REJECTED",
    })
    void namesTheStatusByTheBankCode(int bankStatusId, PaymentStatus expected) {
        assertThat(mapper.toPayment(document(bankStatusId, null, false, List.of())).status()).isEqualTo(expected);
        assertThat(log.warnings()).isEmpty();
    }

    @Test
    void returnsADocumentWithAnUnknownStatusAndReportsTheCode() {
        Payment payment = mapper.toPayment(document(17099, "На исполнении в АБС", false, executedRequisites()));

        assertThat(payment.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(payment.statusDescription()).isEqualTo("На исполнении в АБС");
        assertThat(payment.amount()).isEqualTo(Money.parse("1450.00"));
        assertThat(log.warnings()).containsExactly("Document 20095197 has an unknown status code 17099");
    }

    @Test
    void listsTheRequisitesTheClientHasNotFilledByTheirTypedNames() {
        BankDocument draft = document(17001, null, false, List.of(
                new BankAttribute("PAYMENT_TYPE", "1"),
                new BankAttribute("PAYMENT_URGENCY", "21"),
                new BankAttribute("CHARGES_TYPE", "1"),
                new BankAttribute("COMMON_COLUMNS_DOC_DATE", "02.12.2026"),
                new BankAttribute("COMMON_COLUMNS_DOC_NUMBER", "17"),
                new BankAttribute("COMMON_COLUMNS_CUSTOMER_ACCOUNT", "BY23BPSB30121962750139330010"),
                new BankAttribute("COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE", "933"),
                new BankAttribute("COMMON_COLUMNS_AMOUNT", ""),
                new BankAttribute("PAYMENT_PURPOSE", null),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT", "ООО Гамма"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "200000103"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "BPSBBY2X"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "112")));

        assertThat(mapper.unfilledRequisites(draft))
                .containsExactly("amount", "purpose", "recipientAccount", "recipientBankName");
    }

    @Test
    void doesNotExpectTheClientToFillWhatTheBankSets() {
        assertThat(mapper.unfilledRequisites(document(17041, null, false, executedRequisites()))).isEmpty();
        assertThat(mapper.unfilledRequisites(document(17001, null, false, List.of())))
                .hasSize(15)
                .doesNotContain("payerUnp", "reference", "receivedAt", "executedAt");
    }

    private static BankDocument document(
            int statusId, String businessDescription, boolean favorite, List<BankAttribute> attributes) {
        return new BankDocument(DOCUMENT_ID, attributes,
                new BankDocument.Status(statusId, "status name", businessDescription), CREATOR_ID, favorite);
    }

    private static List<BankAttribute> executedRequisites() {
        return List.of(
                new BankAttribute("PAYMENT_TYPE", "1"),
                new BankAttribute("COMMON_COLUMNS_CUSTOMER_UNP", "791006979"),
                new BankAttribute("CONTRAGENT_BANK_NAME", "ОАО 'СБЕР БАНК' Г.МИНСК"),
                new BankAttribute("PAYMENT_PURPOSE", "Арендная плата за июнь 2026 г."),
                new BankAttribute("PAYMENT_URGENCY", "21"),
                new BankAttribute("CHARGES_TYPE", "1"),
                new BankAttribute("COMMON_COLUMNS_DOC_DATE", "04.06.2026"),
                new BankAttribute("COMMON_COLUMNS_DOC_NUMBER", "2026001"),
                new BankAttribute("COMMON_COLUMNS_CUSTOMER_ACCOUNT", "BY23BPSB30121962750139330010"),
                new BankAttribute("COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE", "933"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT", "ООО Бизнес-центр Меридиан"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "200000116"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "BY42BPSB30121962750139500000"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "BPSBBY2X"),
                new BankAttribute("COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "112"),
                new BankAttribute("COMMON_COLUMNS_AMOUNT", "1450.00"),
                new BankAttribute("COMMON_COLUMNS_DATE_RECEIVED", "04.06.2026 16:22:14"),
                new BankAttribute("COMMON_COLUMNS_DATE_EXECUTION", "04.06.2026 16:25:13"),
                new BankAttribute("COMMON_COLUMNS_DOC_REFERENCE", "IFT0000020095197"));
    }
}
