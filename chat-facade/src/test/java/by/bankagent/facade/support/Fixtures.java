package by.bankagent.facade.support;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.ClientType;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.SourceType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.PaymentWarningCode;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import org.jspecify.annotations.Nullable;

/** Contract objects the stand-in services answer with. Synthetic data only. */
public final class Fixtures {

    public static final long CLIENT_ID = 2000000020L;
    public static final long OTHER_CLIENT_ID = 2000000021L;
    public static final long UNKNOWN_TO_BANK_CLIENT_ID = 2000000099L;
    public static final long DEMO_USER_ID = 30700047L;
    public static final String PAYER_ACCOUNT = "BY86AKBB30120000000040000000";
    public static final String REQUISITES_HASH = "sha256:5f0c1d2e8a4b";

    private static final Instant PREPARED_AT = Instant.parse("2026-11-23T10:15:00Z");
    private static final SourceRef DOCUMENT_SOURCE = new SourceRef(
            SourceType.PAYMENT_DOCUMENT, "GET /api/v1/clients/{id}/documents", "20095192", "IFT0000020095192");

    private Fixtures() {
    }

    public static ClientProfile profile(long clientId, String name) {
        return new ClientProfile(clientId, name, "190000020", ClientType.SOLE_PROPRIETOR,
                List.of(PAYER_ACCOUNT, "BY13AKBB30120000000050000000"));
    }

    /** A complete answer of the agent: facts with sources, an assumption, a gap and a trace step. */
    public static AgentReply answer(String turnId, String text) {
        TurnStep step = new TurnStep("step-" + turnId, 1, StepType.TOOL_CALL, "find_payments",
                Map.of("counterparty", "ООО Альфа"), "Найден 1 платёж", List.of(DOCUMENT_SOURCE),
                StepStatus.SUCCEEDED, null, 120);
        return new AgentReply(turnId, TurnStatus.COMPLETED, text,
                List.of(new AnswerFact("Платёж на 1250.00 BYN исполнен", step.stepId(), List.of(DOCUMENT_SOURCE))),
                List.of(new Assumption("Имеется в виду последний платёж", "В запросе нет даты", null)),
                List.of(new DataGap("Банк не отдаёт поступления", "Они не учтены")),
                List.of(), null, List.of(step), List.of(), "default", null, PREPARED_AT);
    }

    public static AgentReply answerWithPaymentCard(String turnId, PaymentIntent intent) {
        return answerWithActions(turnId, "Черновик платежа подготовлен. Подтвердите отправку.",
                new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, intent));
    }

    public static AgentReply answerWithActions(String turnId, String text, UiAction... actions) {
        AgentReply plain = answer(turnId, text);
        return new AgentReply(plain.turnId(), plain.status(), plain.text(), plain.facts(), plain.assumptions(),
                plain.gaps(), plain.missing(), plain.clarificationReason(), plain.steps(), List.of(actions),
                plain.modelProfile(), null, plain.createdAt());
    }

    /** What the agent says about a dialog event: a plain message without facts or steps. */
    public static AgentReply eventReply(String turnId, String text) {
        return new AgentReply(turnId, TurnStatus.COMPLETED, text, List.of(), List.of(), List.of(), List.of(), null,
                List.of(), List.of(), null, null, PREPARED_AT);
    }

    public static AgentReply failedTurn(String turnId, String errorCode, String text) {
        return new AgentReply(turnId, TurnStatus.FAILED, text, List.of(), List.of(), List.of(), List.of(), null,
                List.of(), List.of(), "default", errorCode, PREPARED_AT);
    }

    public static PaymentIntent intent(
            String intentId, long clientId, String chatId, PaymentIntentStatus status,
            @Nullable PaymentIntentCloseReason closeReason) {
        PaymentRequisites requisites = new PaymentRequisites(
                new Money(new BigDecimal("1250.00")), "BYN", "Оплата по договору 17 за ноябрь", PAYER_ACCOUNT,
                new PaymentRecipient("ООО Альфа", "100000101", "BY20OLMP31350000001000000933",
                        "ОАО Белгазпромбанк", "OLMPBY2X"));
        boolean awaiting = status == PaymentIntentStatus.AWAITING_CONFIRMATION;
        boolean confirmed = status == PaymentIntentStatus.CONFIRMED;
        return new PaymentIntent(intentId, clientId, chatId, status, closeReason, requisites, REQUISITES_HASH,
                List.of(new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, DOCUMENT_SOURCE)),
                List.of(new PaymentWarning(PaymentWarningCode.INSUFFICIENT_FUNDS, "Средств может не хватить",
                        new Money(new BigDecimal("18.00")), new Money(new BigDecimal("1250.00")),
                        new Money(new BigDecimal("1232.00")))),
                20095400L, confirmed ? PaymentStatus.ACCEPTED : PaymentStatus.READY_TO_SIGN,
                confirmed ? "IFT0000020095400" : null, 3, PREPARED_AT, PREPARED_AT.plusSeconds(300),
                awaiting ? null : PREPARED_AT.plusSeconds(60));
    }

    public static Payment payment(long documentId, PaymentStatus status, @Nullable String documentDate) {
        boolean draft = documentDate == null;
        return new Payment(documentId, status, null,
                draft ? null : LocalDate.parse(documentDate), draft ? null : "17",
                draft ? null : new Money(new BigDecimal("1250.00")), draft ? null : "BYN",
                draft ? null : "Оплата по договору", PAYER_ACCOUNT, "190000020", "ООО Альфа", "100000101",
                "BY20OLMP31350000001000000933", "ОАО Белгазпромбанк", "OLMPBY2X", "BY", "PAYMENT_ORDER", "NORMAL",
                "SHA", status == PaymentStatus.EXECUTED ? "IFT00000" + documentId : null,
                draft ? null : Instant.parse(documentDate + "T09:00:00Z"),
                status == PaymentStatus.EXECUTED ? Instant.parse(documentDate + "T09:05:00Z") : null, false,
                DEMO_USER_ID);
    }
}
