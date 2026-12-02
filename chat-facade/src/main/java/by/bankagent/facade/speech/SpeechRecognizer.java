package by.bankagent.facade.speech;

import java.io.InputStream;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.contracts.llm.LlmServiceApi;
import by.bankagent.contracts.llm.TranscriptionResponse;
import by.bankagent.platform.error.ApiException;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Speech recognition by {@code llm-service}. The recording is passed on as a stream and never held in memory. */
public class SpeechRecognizer {

    private static final long UNKNOWN_LENGTH = -1;

    private final RestClient llmService;

    public SpeechRecognizer(RestClient llmService) {
        this.llmService = llmService;
    }

    /**
     * @param contentLength size of the recording in bytes, or a negative number when it is not known in advance
     * @param language      ISO 639-1 hint of the spoken language
     * @return the recognized text; blank when the recording holds no speech
     */
    public String transcribe(MediaType contentType, InputStream audio, long contentLength, String language) {
        RestClient.RequestBodySpec request = llmService.post()
                .uri(uri -> uri.path(LlmServiceApi.TRANSCRIPTIONS)
                        .queryParam(LlmServiceApi.PARAM_LANGUAGE, language)
                        .build())
                .contentType(contentType);
        if (contentLength > UNKNOWN_LENGTH) {
            request.contentLength(contentLength);
        }
        try {
            TranscriptionResponse response = request.body(audio::transferTo)
                    .retrieve()
                    .body(TranscriptionResponse.class);
            return response == null || response.text() == null ? "" : response.text();
        } catch (ApiException failure) {
            throw unavailableIfNoAnswer(failure);
        } catch (RestClientException unreadable) {
            throw new ApiException(LlmErrorCode.LLM_UNAVAILABLE, unreadable);
        }
    }

    /**
     * A recognition service that cannot be reached is named as such, not as some internal service. Its own
     * {@code LLM_UNAVAILABLE} is renamed too: the detail of llm-service speaks of "the model", while here
     * only speech recognition is down and the user can still type the request.
     */
    private static ApiException unavailableIfNoAnswer(ApiException failure) {
        boolean noAnswer = failure.hasCode(CommonErrorCode.DEPENDENCY_UNAVAILABLE)
                || failure.hasCode(CommonErrorCode.DEPENDENCY_TIMEOUT)
                || failure.hasCode(LlmErrorCode.LLM_UNAVAILABLE);
        return noAnswer ? new ApiException(LlmErrorCode.LLM_UNAVAILABLE, failure) : failure;
    }
}
