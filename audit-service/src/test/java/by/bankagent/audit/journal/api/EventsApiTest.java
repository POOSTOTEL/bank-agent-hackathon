package by.bankagent.audit.journal.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import by.bankagent.audit.JournalStand;
import by.bankagent.audit.SampleEvents;
import by.bankagent.audit.journal.AuditJournal;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

class EventsApiTest extends JournalStand {

    private static final String EVENTS = "/internal/v1/events";
    private static final Instant T0 = Instant.parse("2026-12-10T09:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditJournal journal;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void returnsEventsFromNewToOldWhateverTheOrderOfArrival() throws Exception {
        long clientId = SampleEvents.newClientId();
        AuditEvent middle = stored(SampleEvents.event().client(clientId).at(T0.plusSeconds(10)));
        AuditEvent newest = stored(SampleEvents.event().client(clientId).at(T0.plusSeconds(20)));
        AuditEvent oldest = stored(SampleEvents.event().client(clientId).at(T0));

        AuditEventPage page = page(eventsOf(clientId));

        assertThat(page.items()).containsExactly(newest, middle, oldest);
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    void filtersByClient() throws Exception {
        long clientId = SampleEvents.newClientId();
        AuditEvent mine = stored(SampleEvents.event().client(clientId));
        stored(SampleEvents.event().client(SampleEvents.newClientId()));

        AuditEventPage page = page(eventsOf(clientId));

        assertThat(page.items()).containsExactly(mine);
    }

    @Test
    void filtersByChat() throws Exception {
        long clientId = SampleEvents.newClientId();
        String chatId = SampleEvents.newId("chat");
        AuditEvent inChat = stored(SampleEvents.event().client(clientId).chat(chatId));
        stored(SampleEvents.event().client(clientId).chat(SampleEvents.newId("chat")));
        stored(SampleEvents.event().client(clientId));

        AuditEventPage page = page(get(EVENTS).param("chatId", chatId));

        assertThat(page.items()).containsExactly(inChat);
    }

    @Test
    void filtersByTurn() throws Exception {
        String chatId = SampleEvents.newId("chat");
        String turnId = SampleEvents.newId("turn");
        AuditEvent inTurn = stored(SampleEvents.event().chat(chatId).turn(turnId));
        stored(SampleEvents.event().chat(chatId).turn(SampleEvents.newId("turn")));
        stored(SampleEvents.event().chat(chatId));

        AuditEventPage page = page(get(EVENTS).param("turnId", turnId));

        assertThat(page.items()).containsExactly(inTurn);
    }

    @Test
    void filtersByTraceId() throws Exception {
        String chatId = SampleEvents.newId("chat");
        String traceId = SampleEvents.newId("trace");
        AuditEvent inTrace = stored(SampleEvents.event().chat(chatId).trace(traceId));
        stored(SampleEvents.event().chat(chatId).trace(SampleEvents.newId("trace")));
        stored(SampleEvents.event().chat(chatId));

        AuditEventPage page = page(get(EVENTS).param("traceId", traceId));

        assertThat(page.items()).containsExactly(inTrace);
    }

    @Test
    void filtersByType() throws Exception {
        long clientId = SampleEvents.newClientId();
        AuditEvent confirmed = stored(SampleEvents.event().client(clientId).type(AuditEventType.PAYMENT_CONFIRMED));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.PAYMENT_CANCELLED));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.USER_MESSAGE));

        AuditEventPage page = page(eventsOf(clientId).param("type", "PAYMENT_CONFIRMED"));

        assertThat(page.items()).containsExactly(confirmed);
    }

    @Test
    void thePeriodIncludesItsStartAndExcludesItsEnd() throws Exception {
        long clientId = SampleEvents.newClientId();
        Instant end = T0.plusSeconds(60);
        stored(SampleEvents.event().client(clientId).at(T0.minusNanos(1_000)));
        AuditEvent atStart = stored(SampleEvents.event().client(clientId).at(T0));
        AuditEvent beforeEnd = stored(SampleEvents.event().client(clientId).at(end.minusNanos(1_000)));
        stored(SampleEvents.event().client(clientId).at(end));

        AuditEventPage page = page(eventsOf(clientId).param("from", T0.toString()).param("to", end.toString()));

        assertThat(page.items()).containsExactly(beforeEnd, atStart);
    }

    @Test
    void appliesOnlyTheLowerOrOnlyTheUpperBoundOfThePeriod() throws Exception {
        long clientId = SampleEvents.newClientId();
        Instant boundary = T0.plusSeconds(60);
        AuditEvent earlier = stored(SampleEvents.event().client(clientId).at(T0));
        AuditEvent later = stored(SampleEvents.event().client(clientId).at(boundary));

        AuditEventPage since = page(eventsOf(clientId).param("from", boundary.toString()));
        AuditEventPage until = page(eventsOf(clientId).param("to", boundary.toString()));

        assertThat(since.items()).containsExactly(later);
        assertThat(until.items()).containsExactly(earlier);
    }

    @Test
    void combinesAllFilters() throws Exception {
        long clientId = SampleEvents.newClientId();
        String chatId = SampleEvents.newId("chat");
        String turnId = SampleEvents.newId("turn");
        String traceId = SampleEvents.newId("trace");
        AuditEvent wanted = stored(SampleEvents.event().client(clientId).chat(chatId).turn(turnId).trace(traceId)
                .type(AuditEventType.TOOL_CALL).at(T0));
        stored(SampleEvents.event().client(clientId).chat(chatId).turn(turnId).trace(traceId)
                .type(AuditEventType.LLM_CALL).at(T0));
        stored(SampleEvents.event().client(clientId).chat(chatId).turn(turnId).trace(traceId)
                .type(AuditEventType.TOOL_CALL).at(T0.plusSeconds(1)));

        AuditEventPage page = page(eventsOf(clientId).param("chatId", chatId).param("turnId", turnId)
                .param("traceId", traceId).param("type", "TOOL_CALL")
                .param("from", T0.toString()).param("to", T0.plusSeconds(1).toString()));

        assertThat(page.items()).containsExactly(wanted);
    }

    @Test
    void returnsAnEmptyPageWhenNothingMatches() throws Exception {
        AuditEventPage page = page(get(EVENTS).param("chatId", SampleEvents.newId("chat")));

        assertThat(page).isEqualTo(new AuditEventPage(List.of(), null));
    }

    @Test
    void walksThroughPagesWithoutLosingOrRepeatingEvents() throws Exception {
        long clientId = SampleEvents.newClientId();
        List<AuditEvent> newestFirst = storedNewestFirst(clientId, 5);

        AuditEventPage first = page(eventsOf(clientId).param("limit", "2"));
        AuditEventPage second = page(eventsOf(clientId).param("limit", "2").param("cursor", first.nextCursor()));
        AuditEventPage third = page(eventsOf(clientId).param("limit", "2").param("cursor", second.nextCursor()));

        assertThat(first.items()).containsExactlyElementsOf(newestFirst.subList(0, 2));
        assertThat(second.items()).containsExactlyElementsOf(newestFirst.subList(2, 4));
        assertThat(third.items()).containsExactlyElementsOf(newestFirst.subList(4, 5));
        assertThat(third.nextCursor()).isNull();
    }

    @Test
    void theLastFullPageHasNoCursor() throws Exception {
        long clientId = SampleEvents.newClientId();
        List<AuditEvent> newestFirst = storedNewestFirst(clientId, 4);

        AuditEventPage first = page(eventsOf(clientId).param("limit", "2"));
        AuditEventPage second = page(eventsOf(clientId).param("limit", "2").param("cursor", first.nextCursor()));

        assertThat(first.nextCursor()).isNotNull();
        assertThat(second.items()).containsExactlyElementsOf(newestFirst.subList(2, 4));
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    void eventsOfTheSameInstantAreOrderedByIdAndSplitBetweenPagesExactly() throws Exception {
        long clientId = SampleEvents.newClientId();
        AuditEvent b = stored(SampleEvents.event().client(clientId).at(T0).id(SampleEvents.newId("b")));
        AuditEvent d = stored(SampleEvents.event().client(clientId).at(T0).id(SampleEvents.newId("d")));
        AuditEvent a = stored(SampleEvents.event().client(clientId).at(T0).id(SampleEvents.newId("a")));
        AuditEvent c = stored(SampleEvents.event().client(clientId).at(T0).id(SampleEvents.newId("c")));

        AuditEventPage first = page(eventsOf(clientId).param("limit", "3"));
        AuditEventPage second = page(eventsOf(clientId).param("limit", "3").param("cursor", first.nextCursor()));

        assertThat(first.items()).containsExactly(d, c, b);
        assertThat(second.items()).containsExactly(a);
        assertThat(second.nextCursor()).isNull();
    }

    @Test
    void returnsFiftyEventsWhenNoLimitIsGiven() throws Exception {
        long clientId = SampleEvents.newClientId();
        List<AuditEvent> newestFirst = storedNewestFirst(clientId, 51);

        AuditEventPage first = page(eventsOf(clientId));
        AuditEventPage second = page(eventsOf(clientId).param("cursor", first.nextCursor()));

        assertThat(first.items()).containsExactlyElementsOf(newestFirst.subList(0, 50));
        assertThat(second.items()).containsExactly(newestFirst.get(50));
    }

    @Test
    void acceptsTheSmallestAndTheLargestLimit() throws Exception {
        long clientId = SampleEvents.newClientId();
        List<AuditEvent> newestFirst = storedNewestFirst(clientId, 201);

        AuditEventPage smallest = page(eventsOf(clientId).param("limit", "1"));
        AuditEventPage largest = page(eventsOf(clientId).param("limit", "200"));

        assertThat(smallest.items()).containsExactly(newestFirst.getFirst());
        assertThat(largest.items()).containsExactlyElementsOf(newestFirst.subList(0, 200));
        assertThat(largest.nextCursor()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "201", "-1"})
    void rejectsALimitOutsideTheContract(String limit) throws Exception {
        mockMvc.perform(get(EVENTS).param("limit", limit))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("limit"));
    }

    @ParameterizedTest
    @CsvSource({
            "cursor, not-a-cursor",
            "type, PAYMENT_STOLEN",
            "from, yesterday",
            "to, 2026-12-10",
            "clientId, abc",
            "limit, many"})
    void rejectsAMalformedParameter(String name, String value) throws Exception {
        mockMvc.perform(get(EVENTS).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.retryable").value(false));
    }

    @Test
    void returnsOneEventAsThePlainObjectOfTheContract() throws Exception {
        AuditEvent event = stored(SampleEvents.event().type(AuditEventType.PAYMENT_CONFIRMED)
                .client(SampleEvents.newClientId()).chat("chat-17").turn("turn-3")
                .trace("4bf92f3577b34da6a3ce929d0e0e4736").at(Instant.parse("2026-12-10T09:00:00.123456Z")));

        mockMvc.perform(get(EVENTS + "/{eventId}", event.eventId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(event.eventId()))
                .andExpect(jsonPath("$.occurredAt").value("2026-12-10T09:00:00.123456Z"))
                .andExpect(jsonPath("$.service").value("payment-processor"))
                .andExpect(jsonPath("$.type").value("PAYMENT_CONFIRMED"))
                .andExpect(jsonPath("$.clientId").value(event.clientId()))
                .andExpect(jsonPath("$.userId").value(SampleEvents.USER_ID))
                .andExpect(jsonPath("$.chatId").value("chat-17"))
                .andExpect(jsonPath("$.turnId").value("turn-3"))
                .andExpect(jsonPath("$.traceId").value("4bf92f3577b34da6a3ce929d0e0e4736"))
                .andExpect(jsonPath("$.payload.amount").value(SampleEvents.AMOUNT))
                .andExpect(jsonPath("$.payload.recipientName").value(SampleEvents.RECIPIENT_NAME))
                .andExpect(jsonPath("$.payload.status").value("CONFIRMED"));
    }

    @Test
    void answersNotFoundForAnUnknownEvent() throws Exception {
        mockMvc.perform(get(EVENTS + "/{eventId}", SampleEvents.newId("missing")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Запрошенный объект не найден."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void offersNoWayToChangeOrDeleteEvents(String method) throws Exception {
        AuditEvent event = stored(SampleEvents.event());

        mockMvc.perform(request(HttpMethod.valueOf(method), EVENTS + "/{eventId}", event.eventId()))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(request(HttpMethod.valueOf(method), EVENTS))
                .andExpect(status().isMethodNotAllowed());
        assertThat(journal.find(event.eventId())).contains(event);
    }

    private AuditEvent stored(SampleEvents.Builder builder) {
        AuditEvent event = builder.build();
        assertThat(journal.append(List.of(event)).stored()).isEqualTo(1);
        return event;
    }

    /** Events one second apart, stored from old to new and returned in the order the API must give. */
    private List<AuditEvent> storedNewestFirst(long clientId, int count) {
        List<AuditEvent> oldestFirst = IntStream.range(0, count)
                .mapToObj(second -> SampleEvents.event().client(clientId).at(T0.plusSeconds(second)).build())
                .toList();
        assertThat(journal.append(oldestFirst).stored()).isEqualTo(count);
        return oldestFirst.reversed();
    }

    private static MockHttpServletRequestBuilder eventsOf(long clientId) {
        return get(EVENTS).param("clientId", Long.toString(clientId));
    }

    private AuditEventPage page(MockHttpServletRequestBuilder request) throws Exception {
        byte[] body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsByteArray();
        return jsonMapper.readValue(body, AuditEventPage.class);
    }
}
