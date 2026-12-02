from collections.abc import Callable, Iterator

import httpx
import pytest

from support.stand import EDGE_URL, BankDocuments, BankMock, ChatSession, sign_in


@pytest.fixture(scope="session")
def http() -> Iterator[httpx.Client]:
    with httpx.Client(timeout=httpx.Timeout(30.0)) as client:
        yield client


@pytest.fixture(scope="session")
def bank_mock(http: httpx.Client) -> BankMock:
    return BankMock(http)


@pytest.fixture(scope="session")
def bank(http: httpx.Client) -> BankDocuments:
    return BankDocuments(http)


@pytest.fixture(autouse=True)
def fresh_bank(bank_mock: BankMock) -> Iterator[None]:
    """Every test starts from the seed data without faults, and leaves no fault behind."""
    bank_mock.reset()
    yield
    bank_mock.clear_faults()


@pytest.fixture
def chat(http: httpx.Client) -> Iterator[Callable[[int], ChatSession]]:
    """Signs clients in and signs them out after the test: a client stays busy for other sessions until then."""
    sessions: list[ChatSession] = []

    def open_session(client_id: int) -> ChatSession:
        sessions.append(sign_in(http, client_id))
        return sessions[-1]

    yield open_session
    for session in sessions:
        http.delete(f"{EDGE_URL}/api/v1/sessions/current", headers=session.headers)
