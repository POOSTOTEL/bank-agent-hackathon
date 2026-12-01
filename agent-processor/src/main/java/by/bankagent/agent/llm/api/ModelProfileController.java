package by.bankagent.agent.llm.api;

import by.bankagent.agent.client.LlmServiceClient;
import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.llm.ModelProfileList;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ModelProfileController {

    private final LlmServiceClient llm;

    ModelProfileController(LlmServiceClient llm) {
        this.llm = llm;
    }

    @GetMapping(AgentProcessorApi.MODEL_PROFILES)
    ModelProfileList modelProfiles() {
        return llm.models();
    }
}
