"""Admin panel in a real browser: from the landing page to the journal, the trace of a turn and the logs."""

import httpx
import pytest
from playwright.sync_api import Page, expect

from support.scenarios import scenario
from support.stand import EDGE_URL, ChatSession

pytestmark = pytest.mark.ui

CLIENT_ID = 2000000020


def open_journal_of_chat(page: Page, chat_id: str) -> None:
    page.goto(f"{EDGE_URL}/")
    page.locator("[data-test=landing-admin-panel]").click()
    page.get_by_role("link", name="Журнал", exact=True).click()
    page.locator("[data-test=filter-chat]").fill(chat_id)
    page.locator("[data-test=filter-apply]").click()


def made_turn(chat) -> ChatSession:
    session = chat(CLIENT_ID)
    session.say_scenario(scenario("repeat-last-payment"))
    session.wait_for_audit(lambda events: any(event["type"] == "PAYMENT_DRAFT_PREPARED" for event in events))
    return session


def test_journal_shows_events_of_the_turn_just_made(page: Page, chat) -> None:
    session = made_turn(chat)

    open_journal_of_chat(page, session.chat_id)

    rows = page.locator("[data-test=journal-row]")
    own_message = rows.filter(has_text="Сообщение пользователя").filter(has_text=scenario("repeat-last-payment").utterance)
    expect(own_message).to_have_count(1)
    expect(rows.filter(has_text="find_payments").first).to_be_visible()
    expect(page.locator("[data-test=journal-mark]").first).to_be_visible()


def test_trace_opens_from_journal(page: Page, chat) -> None:
    session = made_turn(chat)

    open_journal_of_chat(page, session.chat_id)
    page.locator("[data-test=trace-link]").first.click()

    expect(page.locator("[data-test=trace-step]").first).to_be_visible()
    expect(page.locator("[data-test=call-details]").first).to_be_visible()


def test_logs_open_with_trace_id(page: Page, chat, http: httpx.Client) -> None:
    if http.get(f"{EDGE_URL}/grafana/api/health").status_code != 200:
        pytest.skip("Grafana is not running: start the stand with --profile observability")
    session = made_turn(chat)

    open_journal_of_chat(page, session.chat_id)
    page.locator("[data-test=logs-link]").first.click()

    trace_id = page.locator("[data-test=logs-trace-id]")
    expect(trace_id).not_to_have_value("")
    expect(page.locator("iframe[src*='/grafana/d/']")).to_be_visible()
    assert f"var-traceId={trace_id.input_value()}" in page.locator("iframe").get_attribute("src")
