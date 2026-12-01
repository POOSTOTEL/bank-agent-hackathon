package by.bankagent.payment.intent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.UnaryOperator;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentRequisites;
import org.junit.jupiter.api.Test;

class RequisitesHashTest {

    private static final PaymentRecipient RECIPIENT = new PaymentRecipient(
            "ООО Альфа", "200000101", "BY02BPSB30121962750139330000", "ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X");
    private static final PaymentRequisites REQUISITES = new PaymentRequisites(
            Money.parse("1250.00"), "BYN", "Оплата по договору № 12", "BY23BPSB30121962750139330010", RECIPIENT);

    @Test
    void hashIsStableSha256Hex() {
        assertThat(RequisitesHash.of(REQUISITES))
                .isEqualTo(RequisitesHash.of(REQUISITES))
                .matches("[0-9a-f]{64}");
    }

    @Test
    void equalAmountsWrittenDifferentlyHashEqually() {
        PaymentRequisites sameAmount = new PaymentRequisites(Money.parse("1250"), REQUISITES.currency(),
                REQUISITES.purpose(), REQUISITES.payerAccount(), RECIPIENT);

        assertThat(RequisitesHash.of(sameAmount)).isEqualTo(RequisitesHash.of(REQUISITES));
    }

    @Test
    void everyRequisiteChangesTheHash() {
        List<PaymentRequisites> changed = List.of(
                with(Money.parse("1250.01"), REQUISITES.currency(), REQUISITES.purpose(), REQUISITES.payerAccount()),
                with(REQUISITES.amount(), "USD", REQUISITES.purpose(), REQUISITES.payerAccount()),
                with(REQUISITES.amount(), REQUISITES.currency(), "Оплата по договору № 13", REQUISITES.payerAccount()),
                with(REQUISITES.amount(), REQUISITES.currency(), REQUISITES.purpose(), "BY54BPSB30121692710539330020"),
                withRecipient(name -> "ООО Альфа Плюс", unp -> unp, account -> account, bank -> bank, bic -> bic),
                withRecipient(name -> name, unp -> "200000102", account -> account, bank -> bank, bic -> bic),
                withRecipient(name -> name, unp -> unp, account -> "BY28BPSB30121962750118273645", bank -> bank,
                        bic -> bic),
                withRecipient(name -> name, unp -> unp, account -> account, bank -> "ОАО 'БЕЛАРУСБАНК'", bic -> bic),
                withRecipient(name -> name, unp -> unp, account -> account, bank -> bank, bic -> "AKBBBY2X"));

        assertThat(changed).extracting(RequisitesHash::of)
                .doesNotContain(RequisitesHash.of(REQUISITES))
                .doesNotHaveDuplicates();
    }

    @Test
    void movingTextBetweenNeighbouringRequisitesChangesTheHash() {
        PaymentRequisites shifted = new PaymentRequisites(REQUISITES.amount(), "BYNО", "плата по договору № 12",
                REQUISITES.payerAccount(), RECIPIENT);

        assertThat(RequisitesHash.of(shifted)).isNotEqualTo(RequisitesHash.of(REQUISITES));
    }

    private static PaymentRequisites with(Money amount, String currency, String purpose, String payerAccount) {
        return new PaymentRequisites(amount, currency, purpose, payerAccount, RECIPIENT);
    }

    private static PaymentRequisites withRecipient(
            UnaryOperator<String> name, UnaryOperator<String> unp, UnaryOperator<String> account,
            UnaryOperator<String> bankName, UnaryOperator<String> bankBic) {
        return new PaymentRequisites(REQUISITES.amount(), REQUISITES.currency(), REQUISITES.purpose(),
                REQUISITES.payerAccount(), new PaymentRecipient(
                        name.apply(RECIPIENT.name()), unp.apply(RECIPIENT.unp()), account.apply(RECIPIENT.account()),
                        bankName.apply(RECIPIENT.bankName()), bankBic.apply(RECIPIENT.bankBic())));
    }
}
