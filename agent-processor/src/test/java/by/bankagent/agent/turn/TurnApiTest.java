package by.bankagent.agent.turn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.agent.support.LlmScript;
import by.bankagent.agent.support.TestData;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.llm.ModelProfile;
import by.bankagent.contracts.llm.ModelProfileList;
import by.bankagent.contracts.llm.ToolMode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class TurnApiTest extends IntegrationTest {

    @Test
    void finishedTurnIsReadBackWithItsTrace() throws Exception {
        llmScript().thenAnswers(LlmScript.answer("Я умею искать платежи и готовить черновики."));
        AgentReply reply = turn("Что ты умеешь?");

        AgentReply stored = reply(mockMvc.perform(get("/internal/v1/turns/" + reply.turnId())));

        assertThat(stored).isEqualTo(reply);
        assertThat(stored.steps()).hasSize(2);
    }

    @Test
    void unknownTurnIsAProblemWithAReadableText() throws Exception {
        mockMvc.perform(get("/internal/v1/turns/no-such-turn"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TURN_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Ход диалога не найден."));
    }

    @Test
    void turnWithoutTextIsRejected() throws Exception {
        mockMvc.perform(post("/internal/v1/turns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":2000000020,\"chatId\":\"chat-1\",\"text\":\" \"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("text"));
    }

    @Test
    void requestedProfileIsSentToTheModelAndAnswersInEnglishOnRequest() throws Exception {
        LlmScript llm = llmScript().thenFails(503, "LLM_UNAVAILABLE", "The model is temporarily unavailable.", true);

        AgentReply reply = reply(mockMvc.perform(post("/internal/v1/turns")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", "en")
                .content(json.writeValueAsString(new TurnRequest(TestData.CLIENT_ID, chatId, "Balance?", "qwen", List.of())))));

        assertThat(llm.requests().getFirst().profile()).isEqualTo("qwen");
        assertThat(llm.requests().getFirst().context().language()).isEqualTo("en");
        assertThat(reply.modelProfile()).isEqualTo("qwen");
        assertThat(reply.text()).isEqualTo("The request could not be processed. The language model is temporarily unavailable. "
                + "No data was received from the bank. Please try again in a minute.");
    }

    @Test
    void modelProfilesComeFromLlmService() throws Exception {
        ModelProfileList profiles = new ModelProfileList(
                List.of(new ModelProfile("stub", "stub-model", ToolMode.NATIVE, null, null, null)), "stub");
        fakes.answers(com.github.tomakehurst.wiremock.client.WireMock.get("/v1/models"), profiles);

        mockMvc.perform(get("/internal/v1/model-profiles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultProfile").value("stub"))
                .andExpect(jsonPath("$.items[0].id").value("stub"));
    }
}
