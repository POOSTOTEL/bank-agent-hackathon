package by.bankagent.admin.models;

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.admin.AdminIntegrationTest;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ModelApiTest extends AdminIntegrationTest {

    private static final String RUN_QUEUED = """
            {"runId": "run-1", "status": "QUEUED", "profiles": ["qwen"], "scenarioCount": 59,
             "startedAt": "2026-11-23T10:15:00Z", "finishedAt": null, "results": [], "failureReason": null}
            """;

    @Test
    void proxiesModelProfiles() throws Exception {
        AGENT.stubFor(WireMock.get(urlEqualTo("/internal/v1/model-profiles")).willReturn(okJson("""
                {"items": [{"id": "qwen", "model": "qwen3-32b", "toolMode": "NATIVE",
                            "inputPricePerMillionTokens": "0.10", "outputPricePerMillionTokens": "0.30",
                            "priceCurrency": "USD"}],
                 "defaultProfile": "qwen"}
                """)));

        mvc.perform(get("/api/admin/v1/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultProfile").value("qwen"))
                .andExpect(jsonPath("$.items[0].model").value("qwen3-32b"))
                .andExpect(jsonPath("$.items[0].inputPricePerMillionTokens").value("0.10"));
    }

    @Test
    void startsEvalRunAndAnswers202() throws Exception {
        AGENT.stubFor(WireMock.post(urlEqualTo("/internal/v1/evals")).willReturn(okJson(RUN_QUEUED)));

        mvc.perform(post("/api/admin/v1/evals")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"profiles\": [\"qwen\"]}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.runId").value("run-1"))
                .andExpect(jsonPath("$.status").value("QUEUED"));

        AGENT.verify(1, postRequestedFor(urlEqualTo("/internal/v1/evals"))
                .withRequestBody(equalToJson("{\"profiles\": [\"qwen\"]}")));
    }

    @Test
    void rejectsEvalRunWithoutProfiles() throws Exception {
        mvc.perform(post("/api/admin/v1/evals")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"profiles\": []}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        AGENT.verify(0, postRequestedFor(urlEqualTo("/internal/v1/evals")));
    }

    @Test
    void readsEvalRun() throws Exception {
        AGENT.stubFor(WireMock.get(urlEqualTo("/internal/v1/evals/run-1")).willReturn(okJson(RUN_QUEUED)));
        AGENT.stubFor(WireMock.get(urlEqualTo("/internal/v1/evals")).willReturn(okJson(
                "{\"items\": [" + RUN_QUEUED + "]}")));

        mvc.perform(get("/api/admin/v1/evals/run-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").value("run-1"))
                .andExpect(jsonPath("$.scenarioCount").value(59));
        mvc.perform(get("/api/admin/v1/evals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].runId").value("run-1"));
    }
}
