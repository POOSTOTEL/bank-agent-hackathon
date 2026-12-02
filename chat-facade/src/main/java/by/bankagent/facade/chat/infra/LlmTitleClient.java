package by.bankagent.facade.chat.infra;

import by.bankagent.contracts.llm.ChatTitleRequest;
import by.bankagent.contracts.llm.ChatTitleResponse;
import by.bankagent.contracts.llm.LlmServiceApi;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;

/** Asks {@code llm-service} for a short title of a chat. */
public class LlmTitleClient {

    /** Limits of {@code ChatTitleRequest}: longer texts are refused by llm-service, so they are cut here. */
    static final int MAX_USER_TEXT = 2000;
    static final int MAX_AGENT_TEXT = 4000;

    private final RestClient llmService;

    public LlmTitleClient(RestClient llmService) {
        this.llmService = llmService;
    }

    /**
     * @throws by.bankagent.platform.error.ApiException when the service does not answer in time or fails
     */
    public String title(String userText, String agentText, @Nullable String modelProfile) {
        ChatTitleResponse response = llmService.post()
                .uri(LlmServiceApi.CHAT_TITLE)
                .body(new ChatTitleRequest(cut(userText, MAX_USER_TEXT), cut(agentText, MAX_AGENT_TEXT), modelProfile))
                .retrieve()
                .body(ChatTitleResponse.class);
        if (response == null) {
            throw new IllegalStateException("llm-service answered the title request without a body");
        }
        return response.title();
    }

    private static String cut(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}
