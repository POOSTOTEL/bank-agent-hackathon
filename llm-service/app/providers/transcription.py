"""Speech recognition: the audio stream is passed on to an OpenAI-compatible /audio/transcriptions as it arrives."""

import time
import uuid
from collections.abc import AsyncIterator

import httpx
from opentelemetry.trace import Tracer

from app.errors import ApiError, ErrorCode
from app.observability.telemetry import OUTCOME_ERROR, OUTCOME_OK, LlmMetrics
from app.schemas import TranscriptionResponse
from app.settings import Settings, provider_key

OPERATION = "transcription"
METRICS_PROFILE = "stt"

# Recognition servers pick the decoder by the file extension.
_EXTENSIONS = {"audio/webm": "webm", "audio/ogg": "ogg", "audio/mp4": "mp4", "audio/mpeg": "mp3", "audio/wav": "wav"}
# The provider could not read the recording: the user has to record it again, repeating the call will not help.
_UNREADABLE_AUDIO_STATUSES = frozenset({400, 415, 422})


def _media_type(content_type: str) -> str:
    return content_type.split(";")[0].strip().lower()


def is_supported_audio(content_type: str) -> bool:
    return _media_type(content_type) in _EXTENSIONS


async def _first_chunk(audio: AsyncIterator[bytes]) -> bytes:
    async for chunk in audio:
        if chunk:
            return chunk
    return b""


class TranscriptionService:
    def __init__(self, settings: Settings, http_client: httpx.AsyncClient, metrics: LlmMetrics, tracer: Tracer) -> None:
        self._settings = settings
        self._http_client = http_client
        self._metrics = metrics
        self._tracer = tracer

    async def transcribe(
        self, audio: AsyncIterator[bytes], content_type: str, language: str | None
    ) -> TranscriptionResponse:
        if not (self._settings.stt_base_url and self._settings.stt_model):
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, "the speech recognition provider is not configured")
        first_chunk = await _first_chunk(audio)
        if not first_chunk:
            raise ApiError(ErrorCode.SPEECH_NOT_RECOGNIZED, "the recording is empty")
        started = time.monotonic()
        model = self._settings.stt_model
        with self._tracer.start_as_current_span("llm.transcription", attributes={"llm.model": model}):
            try:
                response = await self._recognize(first_chunk, audio, content_type, language)
            except ApiError:
                self._metrics.record_request(
                    OPERATION, METRICS_PROFILE, model, OUTCOME_ERROR, time.monotonic() - started
                )
                raise
        self._metrics.record_request(OPERATION, METRICS_PROFILE, model, OUTCOME_OK, time.monotonic() - started)
        return response

    async def _recognize(
        self, first_chunk: bytes, rest: AsyncIterator[bytes], content_type: str, language: str | None
    ) -> TranscriptionResponse:
        boundary = uuid.uuid4().hex
        fields = {"model": self._settings.stt_model, "response_format": "json"}
        if language:
            fields["language"] = language
        try:
            # The body cannot be replayed once it has been streamed, so this call is never retried.
            response = await self._http_client.post(
                f"{self._settings.stt_base_url.rstrip('/')}/audio/transcriptions",
                content=_multipart(boundary, fields, _media_type(content_type), first_chunk, rest),
                headers={
                    "Authorization": f"Bearer {provider_key(self._settings.stt_api_key)}",
                    "Content-Type": f"multipart/form-data; boundary={boundary}",
                },
                timeout=self._settings.stt_timeout_seconds,
            )
        except httpx.HTTPError as error:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"transcription: {type(error).__name__}: {error}") from error
        if response.status_code in _UNREADABLE_AUDIO_STATUSES:
            raise ApiError(
                ErrorCode.SPEECH_NOT_RECOGNIZED, f"the provider rejected the audio: HTTP {response.status_code}"
            )
        if not response.is_success:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, f"transcription: HTTP {response.status_code}")
        try:
            body = response.json()
        except ValueError as error:
            raise ApiError(ErrorCode.LLM_UNAVAILABLE, "transcription: the response is not JSON") from error
        text = body.get("text") if isinstance(body, dict) else None
        if not isinstance(text, str) or not text.strip():
            raise ApiError(ErrorCode.SPEECH_NOT_RECOGNIZED, "no speech in the recording")
        recognized_language = body.get("language")
        return TranscriptionResponse(
            text=text.strip(),
            language=recognized_language if isinstance(recognized_language, str) else language,
            model=self._settings.stt_model,
        )


async def _multipart(
    boundary: str, fields: dict[str, str], media_type: str, first_chunk: bytes, rest: AsyncIterator[bytes]
) -> AsyncIterator[bytes]:
    """multipart/form-data body produced chunk by chunk, so the audio is never held in memory as a whole."""
    for name, value in fields.items():
        yield f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode()
    yield (
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="audio.{_EXTENSIONS[media_type]}"\r\n'
        f"Content-Type: {media_type}\r\n\r\n"
    ).encode()
    yield first_chunk
    async for chunk in rest:
        yield chunk
    yield f"\r\n--{boundary}--\r\n".encode()
