import asyncio
from collections.abc import AsyncIterator

from tests.conftest import PROVIDER_KEY, ServiceFactory
from tests.fake_provider import FakeProvider, Reply

STT = "/audio/transcriptions"
_WAIT_SECONDS = 5


def stt_settings(provider: FakeProvider) -> dict[str, object]:
    return {"stt_base_url": provider.base_url, "stt_api_key": PROVIDER_KEY, "stt_model": "fake-whisper"}


async def test_passes_the_audio_on_while_it_is_still_being_received(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(STT, Reply({"text": " Покажи остатки ", "language": "russian"}))
    upstream_got_first_chunk_in_time = []

    async def audio() -> AsyncIterator[bytes]:
        yield b"first-chunk"
        received = await asyncio.to_thread(provider.first_chunk_received.wait, _WAIT_SECONDS)
        upstream_got_first_chunk_in_time.append(received)
        yield b"second-chunk"

    async with start_service(**stt_settings(provider)) as service:
        response = await service.client.post(
            "/v1/transcriptions?language=ru", content=audio(), headers={"Content-Type": "audio/webm;codecs=opus"}
        )

    assert response.status_code == 200
    assert response.json() == {"text": "Покажи остатки", "language": "russian", "model": "fake-whisper"}
    assert upstream_got_first_chunk_in_time == [True]
    sent = provider.requests_to(STT)[0]
    assert sent.headers["authorization"] == f"Bearer {PROVIDER_KEY}"
    assert sent.headers.get("transfer-encoding") == "chunked"
    assert "content-length" not in sent.headers
    boundary = sent.headers["content-type"].split("boundary=")[1]
    assert sent.headers["content-type"].startswith("multipart/form-data")
    body = sent.body.decode()
    assert f'--{boundary}\r\nContent-Disposition: form-data; name="model"\r\n\r\nfake-whisper\r\n' in body
    assert f'--{boundary}\r\nContent-Disposition: form-data; name="language"\r\n\r\nru\r\n' in body
    assert (
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="audio.webm"\r\n'
        f"Content-Type: audio/webm\r\n\r\nfirst-chunksecond-chunk\r\n--{boundary}--\r\n"
    ) in body


async def test_language_hint_is_returned_when_the_provider_names_none(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(STT, Reply({"text": "Привет"}), Reply({"text": "Привет"}))

    async with start_service(**stt_settings(provider)) as service:
        hinted = await service.client.post(
            "/v1/transcriptions?language=ru", content=b"audio", headers={"Content-Type": "audio/mpeg"}
        )
        plain = await service.client.post("/v1/transcriptions", content=b"audio", headers={"Content-Type": "audio/wav"})

    assert hinted.json()["language"] == "ru"
    assert plain.json()["language"] is None
    first, second = provider.requests_to(STT)
    assert 'filename="audio.mp3"' in first.body.decode()
    assert 'name="language"' not in second.body.decode()


async def test_empty_recording_is_not_sent_to_the_provider(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    async with start_service(**stt_settings(provider)) as service:
        response = await service.client.post("/v1/transcriptions", content=b"", headers={"Content-Type": "audio/webm"})

    assert response.status_code == 422
    assert response.json()["code"] == "SPEECH_NOT_RECOGNIZED"
    assert provider.requests == []


async def test_blank_text_means_no_speech(provider: FakeProvider, start_service: ServiceFactory) -> None:
    provider.enqueue(STT, Reply({"text": "  "}))

    async with start_service(**stt_settings(provider)) as service:
        response = await service.client.post(
            "/v1/transcriptions", content=b"hiss", headers={"Content-Type": "audio/ogg"}
        )

    assert response.status_code == 422
    assert response.json()["code"] == "SPEECH_NOT_RECOGNIZED"
    assert "распознать речь" in response.json()["detail"]


async def test_audio_the_provider_cannot_read_means_no_speech(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(STT, Reply({"error": "invalid audio"}, status=400))

    async with start_service(**stt_settings(provider)) as service:
        response = await service.client.post(
            "/v1/transcriptions", content=b"junk", headers={"Content-Type": "audio/mp4"}
        )

    assert response.status_code == 422
    assert response.json()["code"] == "SPEECH_NOT_RECOGNIZED"


async def test_provider_failure_is_llm_unavailable_without_a_retry(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    provider.enqueue(STT, Reply({"error": "down"}, status=500), Reply({"text": "late"}))

    async with start_service(**stt_settings(provider)) as service:
        response = await service.client.post(
            "/v1/transcriptions", content=b"audio", headers={"Content-Type": "audio/webm"}
        )

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"
    assert len(provider.requests_to(STT)) == 1


async def test_transcription_is_unavailable_when_not_configured(start_service: ServiceFactory) -> None:
    async with start_service() as service:
        response = await service.client.post(
            "/v1/transcriptions", content=b"audio", headers={"Content-Type": "audio/webm"}
        )

    assert response.status_code == 503
    assert response.json()["code"] == "LLM_UNAVAILABLE"


async def test_body_that_is_not_supported_audio_is_malformed(
    provider: FakeProvider, start_service: ServiceFactory
) -> None:
    async with start_service(**stt_settings(provider)) as service:
        response = await service.client.post(
            "/v1/transcriptions", content=b"{}", headers={"Content-Type": "application/json"}
        )

    assert response.status_code == 400
    assert response.json()["code"] == "MALFORMED_REQUEST"
    assert provider.requests == []
