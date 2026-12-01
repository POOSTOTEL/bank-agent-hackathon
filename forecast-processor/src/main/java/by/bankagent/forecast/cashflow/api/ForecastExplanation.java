package by.bankagent.forecast.cashflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.Fact;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.SourceType;
import by.bankagent.contracts.forecast.ExpectedDebitBasis;
import by.bankagent.forecast.cashflow.AccountFunds;
import by.bankagent.forecast.cashflow.ExecutedPayment;
import by.bankagent.forecast.cashflow.ExpectedOutflow;
import by.bankagent.forecast.cashflow.ForecastReport;
import by.bankagent.forecast.cashflow.PaymentHistory;
import by.bankagent.forecast.cashflow.PlannedDebit;
import by.bankagent.forecast.cashflow.Recipient;
import by.bankagent.forecast.cashflow.RegularSeries;
import by.bankagent.forecast.cashflow.Rhythm;
import by.bankagent.forecast.cashflow.SeriesProjection;
import by.bankagent.forecast.cashflow.SeriesProjection.Occurrence;
import org.jspecify.annotations.Nullable;

/**
 * Explains a forecast with data: facts carry the bank source of every figure, each assumption is a
 * separate entry with its basis and caveat, gaps say what the data lacks and how that shifts the result.
 */
final class ForecastExplanation {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final String DATE_SEPARATOR = ", ";

    private final ForecastReport report;

    ForecastExplanation(ForecastReport report) {
        this.report = report;
    }

    List<Fact> facts() {
        List<Fact> facts = new ArrayList<>();
        for (AccountFunds funds : report.funds()) {
            facts.add(new Fact(
                    "Остаток на счёте %s: %s.".formatted(funds.account(), money(funds.balance())),
                    List.of(SourceRef.accountBalance(funds.account()))));
        }
        if (report.funds().size() > 1) {
            facts.add(new Fact(
                    "Сумма остатков по счетам (%d): %s."
                            .formatted(report.funds().size(), money(report.forecast().currentBalance())),
                    report.funds().stream().map(funds -> SourceRef.accountBalance(funds.account())).toList()));
        }
        historyFact().ifPresent(facts::add);
        report.forecast().regularSeries().stream().map(projection -> seriesFact(projection.series())).forEach(facts::add);
        acceptedOutflows().stream().map(this::acceptedDocumentFact).forEach(facts::add);
        return facts;
    }

    List<Assumption> assumptions() {
        List<Assumption> assumptions = new ArrayList<>();
        report.forecast().regularSeries().forEach(projection -> assumptions.addAll(seriesAssumptions(projection)));
        acceptedOutflows().stream().map(this::acceptedDocumentAssumption).forEach(assumptions::add);
        report.plannedDebits().stream().map(this::plannedDebitAssumption).forEach(assumptions::add);
        assumptions.add(new Assumption(
                "Других списаний до %s включительно не будет.".formatted(date(report.horizonTo())),
                "Учтены только регулярные платежи, документы, принятые банком, и платежи из запроса.",
                "Разовые платежи предсказать по истории нельзя."));
        return assumptions;
    }

    List<DataGap> gaps() {
        List<DataGap> gaps = new ArrayList<>();
        gaps.add(new DataGap(
                "Банк не отдаёт поступления на счета.",
                "Поступления не учтены: фактический остаток может оказаться выше прогнозного."));
        if (report.funds().isEmpty() && report.otherCurrencyFunds().isEmpty() && report.unavailableFunds().isEmpty()) {
            gaps.add(new DataGap("Банк не вернул ни одного счёта клиента.", "Текущий остаток принят равным нулю."));
        }
        report.unavailableFunds().forEach(funds -> gaps.add(new DataGap(
                "Остаток на счёте %s недоступен: %s".formatted(funds.account(), funds.message()),
                "Остаток этого счёта не вошёл в расчёт: прогнозный остаток может быть занижен.")));
        report.otherCurrencyFunds().forEach(funds -> gaps.add(new DataGap(
                "Счёт %s ведётся в валюте %s.".formatted(funds.account(), funds.currency()),
                "Его остаток не вошёл в прогноз в %s: курсы валют не применяются.".formatted(report.currency()))));
        gaps.addAll(historyGaps());
        return gaps;
    }

    private Optional<Fact> historyFact() {
        PaymentHistory history = report.history();
        if (history.executed().isEmpty()) {
            return Optional.empty();
        }
        BigDecimal total = history.executed().stream().map(ExecutedPayment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Optional.of(new Fact(
                "Исполненные платежи с %s по %s: количество - %d, сумма - %s.".formatted(
                        date(history.firstExecutionDate().orElseThrow()),
                        date(history.lastExecutionDate().orElseThrow()),
                        history.executed().size(),
                        money(total)),
                List.of(new SourceRef(SourceType.PAYMENT_DOCUMENT, BankOperation.DOCUMENT_LIST.signature(), null, null))));
    }

    private Fact seriesFact(RegularSeries series) {
        String amounts = series.smallestAmount().compareTo(series.largestAmount()) == 0
                ? "сумма каждого - %s".formatted(money(series.typicalAmount()))
                : "суммы от %s до %s, медиана - %s".formatted(
                        money(series.smallestAmount()), money(series.largestAmount()), money(series.typicalAmount()));
        return new Fact(
                "Получатель %s: платежи идут с шагом около %s, подряд - %d (с %s по %s), %s.".formatted(
                        label(series.recipient()),
                        step(series.rhythm()),
                        series.payments().size(),
                        date(series.firstPayment().date()),
                        date(series.lastPayment().date()),
                        amounts),
                series.payments().stream()
                        .map(payment -> SourceRef.paymentDocument(payment.documentId(), payment.reference()))
                        .toList());
    }

    private Fact acceptedDocumentFact(ExpectedOutflow outflow) {
        long documentId = outflow.sourceDocumentIds().getFirst();
        return new Fact(
                "Документ %d в статусе «Принят банком»: %s, получатель %s, сумма ещё не списана."
                        .formatted(documentId, money(outflow.amount()), label(outflow.recipient())),
                List.of(SourceRef.paymentDocument(documentId, null)));
    }

    private List<Assumption> seriesAssumptions(SeriesProjection projection) {
        RegularSeries series = projection.series();
        String recipient = label(series.recipient());
        String typicalAmount = money(series.typicalAmount());
        if (projection.ended()) {
            return List.of(new Assumption(
                    "Регулярный платёж получателю %s больше не ожидается.".formatted(recipient),
                    "Очередной платёж ожидался %s и не найден ни среди исполненных, ни среди принятых банком."
                            .formatted(date(series.nextExpectedDate())),
                    "Если платёж лишь задерживается, списания в прогнозе занижены на %s.".formatted(typicalAmount)));
        }
        String rhythmBasis = "Платежей подряд с шагом около %s - %d, последний - %s; сумма - медиана этих платежей."
                .formatted(step(series.rhythm()), series.payments().size(), date(series.lastPayment().date()));
        List<Assumption> assumptions = new ArrayList<>();
        List<Occurrence> onTime = new ArrayList<>();
        for (Occurrence occurrence : projection.occurrences()) {
            if (occurrence.coveredBy() != null) {
                assumptions.add(new Assumption(
                        "Документ %d, принятый банком, - это очередной регулярный платёж получателю %s; второй раз он не учтён."
                                .formatted(occurrence.coveredBy().documentId(), recipient),
                        "Тот же получатель, дата близка к ожидаемой (%s), сумма близка к обычной (%s)."
                                .formatted(date(occurrence.expectedDate()), typicalAmount),
                        "Если это отдельный платёж, списания в прогнозе занижены на %s.".formatted(typicalAmount)));
            } else if (occurrence.isOverdue()) {
                assumptions.add(new Assumption(
                        "Платёж получателю %s ожидался %s и ещё не списан: учтён сегодняшним днём (%s) на %s.".formatted(
                                recipient, date(occurrence.expectedDate()), date(occurrence.debitDate()), typicalAmount),
                        rhythmBasis,
                        "Платёж мог быть отменён или уйдёт позже; сумма может отличаться."));
            } else {
                onTime.add(occurrence);
            }
        }
        if (!onTime.isEmpty()) {
            String dates = onTime.stream()
                    .map(occurrence -> date(occurrence.debitDate()))
                    .collect(Collectors.joining(DATE_SEPARATOR));
            String text = onTime.size() == 1
                    ? "Платёж получателю %s повторится %s на %s.".formatted(recipient, dates, typicalAmount)
                    : "Платежи получателю %s повторятся %s; сумма каждого - %s.".formatted(recipient, dates, typicalAmount);
            assumptions.add(new Assumption(
                    text, rhythmBasis, "Дата может сдвинуться, сумма - отличаться, платёж может не повториться."));
        }
        return assumptions;
    }

    private Assumption acceptedDocumentAssumption(ExpectedOutflow outflow) {
        return new Assumption(
                "Документ %d на %s будет списан %s."
                        .formatted(outflow.sourceDocumentIds().getFirst(), money(outflow.amount()), date(outflow.date())),
                "Документ в статусе «Принят банком».",
                "Банк может отклонить документ, например при нехватке средств; тогда списания не будет.");
    }

    private Assumption plannedDebitAssumption(PlannedDebit planned) {
        String description = planned.description() == null || planned.description().isBlank()
                ? ""
                : " («%s»)".formatted(planned.description().strip());
        LocalDate debitDate = planned.date() == null ? report.today() : planned.date();
        return new Assumption(
                "Запланированный платёж на %s%s будет выполнен %s."
                        .formatted(money(planned.amount()), description, date(debitDate)),
                planned.date() == null
                        ? "Сумма указана в запросе; дата не названа - принят сегодняшний день."
                        : "Сумма и дата указаны в запросе.",
                "Платёж ещё не создан в банке, реквизиты не проверялись.");
    }

    private List<DataGap> historyGaps() {
        PaymentHistory history = report.history();
        List<DataGap> gaps = new ArrayList<>();
        LocalDate shortHistoryBoundary = report.shortHistoryBoundary();
        if (history.executed().isEmpty()) {
            gaps.add(new DataGap(
                    "С %s нет ни одного исполненного платежа.".formatted(date(report.historyFrom())),
                    "Регулярные списания определить не по чему: в прогнозе только документы, принятые банком, "
                            + "и платежи из запроса."));
        } else if (history.firstExecutionDate().orElseThrow().isAfter(shortHistoryBoundary)) {
            gaps.add(new DataGap(
                    "История платежей начинается %s: она короче периода с %s, нужного для уверенного поиска "
                            .formatted(date(history.firstExecutionDate().orElseThrow()), date(shortHistoryBoundary))
                            + "регулярных списаний.",
                    "Регулярные платежи могли остаться невыявленными: ожидаемые списания могут быть занижены."));
        }
        if (history.otherCurrencyCount() > 0) {
            gaps.add(new DataGap(
                    "Документов в валюте, отличной от %s: %d.".formatted(report.currency(), history.otherCurrencyCount()),
                    "Они не учтены ни в истории, ни в ожидаемых списаниях: курсы валют не применяются."));
        }
        history.acceptedWithoutAmount().forEach(documentId -> gaps.add(new DataGap(
                "У документа %d в статусе «Принят банком» нет суммы.".formatted(documentId),
                "Списание по нему не учтено: ожидаемые списания могут быть занижены.")));
        return gaps;
    }

    private List<ExpectedOutflow> acceptedOutflows() {
        return report.forecast().outflows().stream()
                .filter(outflow -> outflow.basis() == ExpectedDebitBasis.ACCEPTED_DOCUMENT)
                .toList();
    }

    private String money(BigDecimal amount) {
        return amount.toPlainString() + " " + report.currency();
    }

    private static String date(LocalDate date) {
        return DATE.format(date);
    }

    private static String step(Rhythm rhythm) {
        return switch (rhythm) {
            case MONTHLY -> "месяца";
            case WEEKLY -> "недели";
        };
    }

    /** Reads naturally after the word "получатель" in any case: the name itself is not declined. */
    private static String label(@Nullable Recipient recipient) {
        if (recipient != null && recipient.name() != null && !recipient.name().isBlank()) {
            return "«%s»".formatted(recipient.name().strip());
        }
        if (recipient != null && recipient.unp() != null && !recipient.unp().isBlank()) {
            return "с УНП " + recipient.unp().strip();
        }
        return "без реквизитов";
    }
}
