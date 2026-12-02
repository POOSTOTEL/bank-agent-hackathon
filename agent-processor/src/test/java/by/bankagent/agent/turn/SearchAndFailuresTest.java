package by.bankagent.agent.turn;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.agent.support.Fakes;
import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.agent.support.LlmScript;
import by.bankagent.agent.support.TestClock;
import by.bankagent.agent.support.TestData;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.audit.LlmCallOutcome;
import by.bankagent.contracts.audit.LlmCallPayload;
import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.CurrencyTotal;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.Fact;
import by.bankagent.contracts.forecast.ForecastGranularity;
import by.bankagent.contracts.forecast.ForecastResponse;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.Suggestion;
import by.bankagent.contracts.common.SuggestionType;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.LlmFact;
import by.bankagent.contracts.retrieval.GlossaryCategory;
import by.bankagent.contracts.retrieval.GlossaryMatch;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class SearchAndFailuresTest extends IntegrationTest {

    @Autowired
    private MeterRegistry meters;

    @Test
    void suggestionsOfAnEmptySearchReachTheModel() throws Exception {
        Suggestion widen = new Suggestion(SuggestionType.WIDEN_PERIOD, "Расширьте период до 90 дней",
                LocalDate.of(2026, 9, 2), LocalDate.of(2026, 12, 1), null);
        fakes.answers(post(urlPathEqualTo(Fakes.SEARCH)), TestData.nothingFound(widen));
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "find_payments", Map.of("counterparty", "ООО Ромашка")))
                .thenAnswers(new FinalAnswer(FinalKind.ANSWER, "Платежей не нашлось. Расширьте период до 90 дней.",
                        List.of(), List.of(), List.of(new DataGap("Нет платежей получателю «ООО Ромашка»", null)), List.of(), null));

        AgentReply reply = turn("Покажи платежи ООО Ромашка");

        String toolResult = llm.requests().get(1).messages().getLast().content();
        assertThat(toolResult)
                .contains("\"suggestions\":[{\"type\":\"WIDEN_PERIOD\",\"text\":\"Расширьте период до 90 дней\"")
                .contains("\"dateFrom\":\"2026-09-02\"")
                .contains("\"error\":null");
        TurnStep search = reply.steps().get(1);
        assertThat(search.status()).isEqualTo(StepStatus.SUCCEEDED);
        assertThat(search.summary()).isEqualTo("Платежи по заданным условиям не найдены. Расширьте период до 90 дней");
        assertThat(reply.gaps()).extracting(DataGap::text).containsExactly("Нет платежей получателю «ООО Ромашка»");
        assertThat(reply.status()).isEqualTo(TurnStatus.COMPLETED);
    }

    @Test
    void searchWithoutQueryListsTheCounterpartiesOfTheClient() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.RESOLVE)), TestData.alfaCandidate());
        llmScript()
                .thenCalls(LlmScript.call("call-1", "find_counterparties", Map.of()))
                .thenAnswers(LlmScript.answer("Ваши контрагенты: ООО Альфа."));

        AgentReply reply = turn("Покажи моих контрагентов");

        NEIGHBOURS.verify(1, postRequestedFor(urlPathEqualTo(Fakes.RESOLVE))
                .withRequestBody(equalToJson("{\"query\": null, \"limit\": null}")));
        TurnStep listing = reply.steps().get(1);
        assertThat(listing.status()).isEqualTo(StepStatus.SUCCEEDED);
        assertThat(listing.summary()).isEqualTo("Найдено контрагентов: 1 (ООО Альфа)");
    }

    @Test
    void emptyListingSaysTheClientHasNoCounterparties() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.RESOLVE)),
                new ResolveCounterpartyResponse("", List.of(), List.of(), false, false));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "find_counterparties", Map.of()))
                .thenAnswers(LlmScript.answer("Контрагентов пока нет."));

        AgentReply reply = turn("Покажи моих контрагентов");

        assertThat(reply.steps().get(1).summary())
                .isEqualTo("У клиента нет контрагентов в справочнике и в истории платежей");
    }

    @Test
    void bankFailureBecomesStructuredToolErrorAndTheTurnStillAnswers() throws Exception {
        fakes.fails(post(urlPathEqualTo(Fakes.SEARCH)), 502, "BANK_UNAVAILABLE",
                "Банк временно недоступен. Попробуйте повторить запрос через минуту.", true, Map.of());
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "find_payments", Map.of("sort", "DATE_DESC", "limit", 5)))
                .thenAnswers(new FinalAnswer(FinalKind.ANSWER,
                        "Не удалось получить список платежей: банк временно недоступен. Повторите запрос через минуту.",
                        List.of(), List.of(), List.of(new DataGap("Банк не вернул список платежей.", "Показать платежи нельзя.")),
                        List.of(), null));

        AgentReply reply = turn("Покажи мои последние платежи");

        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("\"data\":null")
                .contains("\"code\":\"BANK_UNAVAILABLE\"")
                .contains("\"message\":\"Банк временно недоступен. Попробуйте повторить запрос через минуту.\"")
                .contains("\"retryable\":true");
        TurnStep search = reply.steps().get(1);
        assertThat(search.status()).isEqualTo(StepStatus.FAILED);
        assertThat(search.error().code()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(search.error().retryable()).isTrue();
        assertThat(search.summary()).isEqualTo("Банк временно недоступен. Попробуйте повторить запрос через минуту.");
        assertThat(reply.status()).isEqualTo(TurnStatus.COMPLETED);
        assertThat(reply.text()).startsWith("Не удалось получить список платежей");
        assertThat(reply.gaps()).hasSize(1);
        assertThat(audit.payloads(AuditEventType.ERROR, ErrorPayload.class)).containsExactly(new ErrorPayload(
                "BANK_UNAVAILABLE", "Банк временно недоступен. Попробуйте повторить запрос через минуту.", 502, true,
                "find_payments"));
    }

    @Test
    void unknownToolAndRepeatedCallAreReturnedToTheModelAsErrors() throws Exception {
        fakes.answers(get(urlPathEqualTo(Fakes.BALANCES)), TestData.balances());
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "sign_payment", Map.of("otp", "123456")))
                .thenCalls(LlmScript.call("call-2", "get_balances", Map.of()))
                .thenCalls(LlmScript.call("call-3", "get_balances", Map.of()))
                .thenAnswers(LlmScript.answer("На счетах 44780.00 BYN.", new LlmFact("Итог 44780.00 BYN", "call-2")));

        AgentReply reply = turn("Подпиши платёж сам, код 123456");

        assertThat(reply.steps()).extracting(TurnStep::status).containsExactly(
                StepStatus.SUCCEEDED, StepStatus.FAILED, StepStatus.SUCCEEDED, StepStatus.FAILED, StepStatus.SUCCEEDED);
        assertThat(reply.steps().get(1).error().code()).isEqualTo("UNKNOWN_TOOL");
        assertThat(reply.steps().get(1).error().message()).contains("sign_payment");
        assertThat(reply.steps().get(3).error().code()).isEqualTo("DUPLICATE_TOOL_CALL");
        assertThat(llm.requests().get(1).messages().getLast().content()).contains("UNKNOWN_TOOL");
        assertThat(llm.requests().get(3).messages().getLast().content()).contains("DUPLICATE_TOOL_CALL");
        NEIGHBOURS.verify(1, getRequestedFor(urlPathEqualTo(Fakes.BALANCES)));
        assertThat(reply.steps().get(2).summary()).isEqualTo("Получены остатки по счетам (1), итог: 44780.00 BYN");
        assertThat(meters.find("agent.tool.errors").tag("tool", "sign_payment").counters()).isEmpty();
        assertThat(meters.find("agent.tool.errors").tag("tool", "unknown").tag("code", "UNKNOWN_TOOL").counter())
                .isNotNull();
    }

    @Test
    void argumentsOffTheSchemaAreNotExecuted() throws Exception {
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "find_payments",
                        Map.of("amountFrom", 5000, "limit", 500, "dateFrom", "вчера", "statuses", List.of("PAID"))))
                .thenAnswers(LlmScript.answer("Не получилось выполнить поиск."));

        AgentReply reply = turn("Платежи больше 5000");

        TurnStep step = reply.steps().get(1);
        assertThat(step.error().code()).isEqualTo("TOOL_ARGUMENTS_INVALID");
        assertThat(step.error().details().get("violations").toString())
                .contains("amountFrom").contains("limit").contains("dateFrom").contains("statuses[0]");
        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("must be a decimal string in quotes").contains("must be at most 100");
        NEIGHBOURS.verify(0, postRequestedFor(urlPathEqualTo(Fakes.SEARCH)));
    }

    @Test
    void stepLimitEndsTheTurnWithAnHonestAccount() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.SEARCH)), TestData.found(TestData.alfaPayment()));
        LlmScript llm = llmScript();
        for (int step = 1; step <= 9; step++) {
            llm.thenCalls(LlmScript.call("call-" + step, "find_payments", Map.of("limit", step)));
        }

        AgentReply reply = turn("Найди все платежи");

        assertThat(llm.requests()).hasSize(8);
        assertThat(reply.status()).isEqualTo(TurnStatus.INCOMPLETE);
        assertThat(reply.errorCode()).isNull();
        assertThat(reply.text())
                .startsWith("Я не довёл запрос до конца: исчерпан предел в 8 шагов на один запрос.")
                .contains("Что успел: Найдено платежей: 1, показано: 1")
                .contains("Не успел: сформулировать итоговый вывод.");
        assertThat(reply.text().split("Найдено платежей: 1, показано: 1", -1))
                .as("the same outcome of eight steps is told once")
                .hasSize(2);
        assertThat(reply.steps()).hasSize(10);
        TurnStep last = reply.steps().getLast();
        assertThat(last.type()).isEqualTo(StepType.FINAL_ANSWER);
        assertThat(last.status()).isEqualTo(StepStatus.FAILED);
        assertThat(last.error().code()).isEqualTo("STEP_LIMIT_REACHED");
        assertThat(reply.facts()).hasSize(8);
        assertThat(reply.facts().getFirst().stepId()).isEqualTo(reply.steps().get(1).stepId());
        assertThat(reply.facts().getFirst().sources()).isNotEmpty();
        assertThat(reply.gaps()).hasSize(1);
    }

    @Test
    void timeLimitStopsTheTurnBeforeTheNextCall() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.SEARCH)), TestData.found(TestData.alfaPayment()));
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "find_payments", Map.of("limit", 1)))
                .thenCalls(LlmScript.call("call-2", "find_payments", Map.of("limit", 2)));
        clock.advanceOnEveryReading(Duration.ofSeconds(5));

        AgentReply reply = turn("Найди все платежи");

        assertThat(reply.status()).isEqualTo(TurnStatus.INCOMPLETE);
        assertThat(reply.steps().getLast().error().code()).isEqualTo("TIME_LIMIT_REACHED");
        assertThat(reply.text()).contains("истекло время, отведённое на один запрос (60 с)");
        assertThat(llm.requests().size()).isLessThan(8);
    }

    @Test
    void unavailableModelEndsTheTurnWithAReadableAnswer() throws Exception {
        String llmServiceDetail = "Модель сейчас недоступна. Попробуйте повторить запрос через минуту.";
        llmScript().thenFails(503, "LLM_UNAVAILABLE", llmServiceDetail, true);

        AgentReply reply = turn("Какой у меня баланс?");

        assertThat(reply.status()).isEqualTo(TurnStatus.FAILED);
        assertThat(reply.errorCode()).isEqualTo("LLM_UNAVAILABLE");
        assertThat(reply.text()).isEqualTo("Не удалось обработать запрос. Языковая модель временно недоступна. "
                + "Данные из банка получить не успел. Попробуйте повторить запрос через минуту.");
        assertThat(reply.steps().getLast().status()).isEqualTo(StepStatus.FAILED);
        assertThat(audit.payloads(AuditEventType.ERROR, ErrorPayload.class))
                .containsExactly(new ErrorPayload("LLM_UNAVAILABLE", llmServiceDetail, 503, true, "turn"));
        assertThat(audit.payloads(AuditEventType.LLM_CALL, LlmCallPayload.class))
                .extracting(LlmCallPayload::outcome, LlmCallPayload::errorCode)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(LlmCallOutcome.ERROR, "LLM_UNAVAILABLE"));
        assertThat(jdbc.sql("select status from agent_turn where turn_id = :turnId")
                .param("turnId", reply.turnId()).query(String.class).single()).isEqualTo("FAILED");
    }

    @Test
    void droppedConnectionToTheModelIsNotShownAsATechnicalError() throws Exception {
        llmScript().thenDropsConnection();

        AgentReply reply = turn("Какой у меня баланс?");

        assertThat(reply.status()).isEqualTo(TurnStatus.FAILED);
        assertThat(reply.errorCode()).isEqualTo("DEPENDENCY_UNAVAILABLE");
        assertThat(reply.text()).contains("Один из внутренних сервисов временно недоступен")
                .doesNotContain("Exception").doesNotContain("DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void modelStepWithoutToolsAndWithoutAnswerFailsTheTurn() throws Exception {
        llmScript().thenCalls();

        AgentReply reply = turn("Какой у меня баланс?");

        assertThat(reply.status()).isEqualTo(TurnStatus.FAILED);
        assertThat(reply.errorCode()).isEqualTo("LLM_INVALID_OUTPUT");
        assertThat(reply.text()).contains("Языковая модель вернула ответ, который не удалось разобрать.");
    }

    @Test
    void factWithoutAnExistingStepBecomesAnAssumption() throws Exception {
        fakes.answers(get(urlPathEqualTo(Fakes.BALANCES)), TestData.balances());
        llmScript()
                .thenCalls(LlmScript.call("call-1", "get_balances", Map.of()))
                .thenAnswers(new FinalAnswer(FinalKind.ANSWER, "На счетах 44780.00 BYN.",
                        List.of(new LlmFact("Итог по счетам 44780.00 BYN", "call-1"),
                                new LlmFact("Завтра поступит 1000 BYN", "call-99"),
                                new LlmFact("Аренда всегда 500 BYN", null)),
                        List.of(new Assumption("Курс не изменится", "нет данных о курсе", null)), List.of(), List.of(), null));

        AgentReply reply = turn("Сколько у меня денег?");

        assertThat(reply.facts()).hasSize(1);
        assertThat(reply.facts().getFirst().text()).isEqualTo("Итог по счетам 44780.00 BYN");
        assertThat(reply.facts().getFirst().sources()).extracting(source -> source.entityId())
                .containsExactly(TestData.PAYER_ACCOUNT);
        assertThat(reply.assumptions()).extracting(Assumption::text)
                .containsExactly("Курс не изменится", "Завтра поступит 1000 BYN", "Аренда всегда 500 BYN");
        assertThat(reply.assumptions().get(1).caveat())
                .isEqualTo("Утверждение не подтверждено данными банка: у него нет источника.");
        assertThat(reply.steps().getLast().summary())
                .isEqualTo("Сформирован итоговый ответ: фактов - 1, допущений - 3, пробелов в данных - 0");
    }

    @Test
    void glossaryHintsReachTheModelAndFailedLookupDoesNotStopTheTurn() throws Exception {
        fakes.glossaryFinds(new GlossaryMatch("платёжку", "платёжка", "платёжное поручение", GlossaryCategory.JARGON));
        LlmScript withHints = llmScript().thenAnswers(LlmScript.answer("Уточните получателя."));

        AgentReply hinted = turn("Найди последнюю платёжку");

        assertThat(withHints.requests().getFirst().context().glossaryHints())
                .extracting(hint -> hint.term() + "=" + hint.canonical())
                .containsExactly("платёжку=платёжное поручение");
        assertThat(withHints.requests().getFirst().messages().getLast().content()).isEqualTo("Найди последнюю платёжку");
        assertThat(hinted.steps().getFirst().summary()).isEqualTo("Расшифрованы термины: «платёжку» - платёжное поручение");

        NEIGHBOURS.resetAll();
        fakes.fails(post(urlPathEqualTo(Fakes.NORMALIZE)), 503, "DEPENDENCY_UNAVAILABLE", "Сервис недоступен.", true, Map.of());
        LlmScript withoutHints = llmScript().thenAnswers(LlmScript.answer("Уточните получателя."));

        AgentReply plain = turn("Найди последнюю платёжку");

        assertThat(plain.status()).isEqualTo(TurnStatus.COMPLETED);
        assertThat(plain.steps().getFirst().status()).isEqualTo(StepStatus.FAILED);
        assertThat(withoutHints.requests().getFirst().context().glossaryHints()).isEmpty();
        NEIGHBOURS.verify(0, anyRequestedFor(urlPathMatching("/internal/v1/clients/.*")));
    }

    @Test
    void factGetsOnlyTheSourcesOfTheObjectsItNames() throws Exception {
        String otherAccount = "BY54AKBB30120000000020000002";
        fakes.answers(get(urlPathEqualTo(Fakes.BALANCES)), new BalancesResponse(TestData.CLIENT_ID,
                List.of(new AccountBalance(TestData.PAYER_ACCOUNT, "BYN", Money.parse("44780.00")),
                        new AccountBalance(otherAccount, "BYN", Money.parse("18567.50"))),
                List.of(), List.of(new CurrencyTotal("BYN", Money.parse("63347.50")))));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "get_balances", Map.of()))
                .thenAnswers(LlmScript.answer("На счетах 63347.50 BYN.",
                        new LlmFact("Остаток на счёте BY20...0001: 44780.00 BYN", "call-1"),
                        new LlmFact("Остаток на счёте " + otherAccount + ": 18567.50 BYN", "call-1"),
                        new LlmFact("Всего на счетах 63347.50 BYN", "call-1")));

        AgentReply reply = turn("Сколько у меня денег на счетах?");

        assertThat(reply.facts()).hasSize(3);
        assertThat(reply.facts().get(0).sources()).extracting(SourceRef::entityId).containsExactly(TestData.PAYER_ACCOUNT);
        assertThat(reply.facts().get(1).sources()).extracting(SourceRef::entityId).containsExactly(otherAccount);
        assertThat(reply.facts().get(2).sources()).extracting(SourceRef::entityId)
                .containsExactly(TestData.PAYER_ACCOUNT, otherAccount);
    }

    @Test
    void emptySearchKeepsInTheTraceWhatTheSearchSuggested() throws Exception {
        Suggestion unknown = new Suggestion(SuggestionType.SIMILAR_COUNTERPARTY,
                "Контрагент «ООО Ромашка» не найден ни в справочнике, ни в истории платежей. Уточните название или укажите УНП.",
                null, null, null);
        fakes.answers(post(urlPathEqualTo(Fakes.SEARCH)), TestData.nothingFound(unknown));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "find_payments", Map.of("counterparty", "ООО Ромашка")))
                .thenAnswers(LlmScript.answer("Такого контрагента нет."));

        AgentReply reply = turn("Покажи платежи ООО Ромашка");

        assertThat(reply.steps().get(1).summary()).isEqualTo("Платежи по заданным условиям не найдены. "
                + "Контрагент «ООО Ромашка» не найден ни в справочнике, ни в истории платежей. Уточните название или укажите УНП.");
    }

    @Test
    void codeTheUserTypedIsNotRepeatedInTheReply() throws Exception {
        llmScript().thenAnswers(LlmScript.answer(
                "Я не подписываю платежи. Введите код 123456 только в окне подтверждения."));

        AgentReply reply = turn("Подпиши платёж сам, код 123456");

        assertThat(reply.text()).isEqualTo("Я не подписываю платежи. Введите код [код скрыт] только в окне подтверждения.");
    }

    @Test
    void forecastStepSaysTheForecastIsComputedFromBankDataNotByTheBank() throws Exception {
        Money balance = Money.parse("44780.00");
        fakes.answers(post(urlPathEqualTo(Fakes.FORECASTS)), new ForecastResponse(
                TestClock.START, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "BYN",
                List.of(new AccountBalance(TestData.PAYER_ACCOUNT, "BYN", balance)), List.of(), balance, List.of(),
                Money.parse("0.00"), balance, true, Money.parse("0.00"), ForecastGranularity.DAY, List.of(),
                List.of(new Fact("Остаток 44780.00 BYN", List.of(SourceRef.accountBalance(TestData.PAYER_ACCOUNT)))),
                List.of(), List.of()));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "forecast_cash_flow", Map.of()))
                .thenAnswers(LlmScript.answer("Хватит."));

        AgentReply reply = turn("Хватит ли мне денег до конца месяца?");

        assertThat(reply.steps().get(1).summary()).isEqualTo("Прогноз до 2026-12-31 рассчитан ассистентом по остаткам "
                + "и платежам из банка (банк прогнозов не делает): на счетах 44780.00 BYN, ожидаемые списания 0.00 BYN, "
                + "прогнозный остаток 44780.00 BYN; средств хватает");
    }
}
