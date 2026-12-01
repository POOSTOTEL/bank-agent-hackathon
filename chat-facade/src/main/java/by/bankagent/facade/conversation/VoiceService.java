package by.bankagent.facade.conversation;

import java.io.InputStream;

import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.facade.FacadeErrorCode;
import by.bankagent.facade.FacadeProperties;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.facade.chat.Chat;
import by.bankagent.facade.conversation.ConversationService.Exchange;
import by.bankagent.facade.speech.BoundedAudioStream;
import by.bankagent.facade.speech.SpeechRecognizer;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** A voice message: the recording is recognized and the text goes through the usual turn. */
@Service
public class VoiceService {

    private final SpeechRecognizer recognizer;
    private final ConversationService conversation;
    private final long maxAudioBytes;

    public VoiceService(SpeechRecognizer recognizer, ConversationService conversation, FacadeProperties properties) {
        this.recognizer = recognizer;
        this.conversation = conversation;
        this.maxAudioBytes = properties.maxAudioSize().toBytes();
    }

    /**
     * @param contentLength declared size of the recording, or a negative number for a chunked upload
     * @throws ApiException {@code AUDIO_TOO_LARGE} or {@code SPEECH_NOT_RECOGNIZED}; the agent is not asked then
     */
    public Exchange exchange(
            Chat chat, MediaType contentType, InputStream audio, long contentLength, @Nullable String modelProfile) {
        CallContext.bindChat(chat.chatId().toString());
        if (contentLength > maxAudioBytes) {
            throw new ApiException(FacadeErrorCode.AUDIO_TOO_LARGE);
        }
        if (contentLength == 0) {
            throw new ApiException(LlmErrorCode.SPEECH_NOT_RECOGNIZED);
        }
        String transcript = recognize(contentType, audio, contentLength).strip();
        if (transcript.isEmpty()) {
            throw new ApiException(LlmErrorCode.SPEECH_NOT_RECOGNIZED);
        }
        return conversation.exchange(chat, transcript, MessageChannel.VOICE, modelProfile);
    }

    private String recognize(MediaType contentType, InputStream audio, long contentLength) {
        BoundedAudioStream bounded = new BoundedAudioStream(audio, maxAudioBytes);
        try {
            return recognizer.transcribe(
                    contentType, bounded, contentLength, FacadeTexts.requestLocale().getLanguage());
        } catch (ApiException failure) {
            if (bounded.limitExceeded()) {
                throw new ApiException(FacadeErrorCode.AUDIO_TOO_LARGE, failure);
            }
            throw failure;
        }
    }
}
