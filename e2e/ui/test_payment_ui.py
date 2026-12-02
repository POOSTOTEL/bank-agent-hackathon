"""Payment repeat in a real browser: landing, client picker, request, card, OTP dialog, «Принят банком»; cancellation."""

import re
import time

import pytest
from playwright.sync_api import Browser, Page, expect

from support.browser import leave_module
from support.stand import EDGE_URL, OTP_CODE, BankDocuments

pytestmark = pytest.mark.ui

CLIENT_UNP = "791006979"
TURN_TIMEOUT_MS = 90_000
VIEWPORT_SETTLE_SECONDS = 3.0
PHONE_VIEWPORT = {"width": 375, "height": 667}
# The stand's default model profile is a real model: the request names the recipient explicitly.
REPEAT_PAYMENT_REQUEST = "Повтори последний платёж Альфе"


def open_chat_with_payment_card(page: Page, start_from_landing: bool = False) -> None:
    if start_from_landing:
        page.goto(f"{EDGE_URL}/")
        page.locator("[data-test=landing-client-app]").click()
    else:
        page.goto(f"{EDGE_URL}/app/clients")
    page.locator("[data-test=client]", has_text=CLIENT_UNP).click()
    page.locator("[data-test=new-chat]").click()
    page.locator("[data-test=message-input]").fill(REPEAT_PAYMENT_REQUEST)
    page.locator("[data-test=send]").click()
    card = page.locator("[data-test=payment-card]")
    expect(card).to_be_visible(timeout=TURN_TIMEOUT_MS)
    expect(card.locator("[data-test=payment-status]")).to_have_text("Ожидает подтверждения")
    expect(card.locator("[data-test=payment-recipient]")).to_have_text("ООО Альфа")
    expect(card.locator("[data-test=payment-sources]")).to_be_visible()


def is_in_viewport(page: Page, selector: str) -> bool:
    box = page.locator(selector).bounding_box()
    viewport = page.viewport_size
    assert viewport is not None
    return (
        box is not None
        and 0 <= box["x"]
        and box["x"] + box["width"] <= viewport["width"]
        and 0 <= box["y"]
        and box["y"] + box["height"] <= viewport["height"]
    )


def expect_in_viewport(page: Page, selector: str) -> None:
    """The bottom sheet slides in, so the position is polled until it settles."""
    deadline = time.monotonic() + VIEWPORT_SETTLE_SECONDS
    while not is_in_viewport(page, selector) and time.monotonic() < deadline:
        page.wait_for_timeout(100)
    assert is_in_viewport(page, selector), f"{selector} is outside the viewport: {page.locator(selector).bounding_box()}"


def signed_documents(bank: BankDocuments) -> dict[int, dict]:
    signed = bank.documents(2000000020, "ACCEPTED") + bank.documents(2000000020, "EXECUTED")
    return {document["documentId"]: document for document in signed}


def test_repeats_a_payment_and_confirms_it_with_otp(page: Page, bank: BankDocuments) -> None:
    signed_before = signed_documents(bank)
    open_chat_with_payment_card(page)

    page.locator("[data-test=payment-confirm]").click()
    dialog = page.locator("[data-test=otp-dialog]")
    expect(dialog).to_be_visible()
    dialog.locator("[data-test=otp-input]").fill(OTP_CODE)
    dialog.locator("[data-test=otp-submit]").click()

    expect(dialog.locator("[data-test=otp-outcome]")).to_contain_text("принят банком", timeout=TURN_TIMEOUT_MS)
    dialog.locator("[data-test=otp-close]").click()
    expect(page.locator("[data-test=payment-status]")).to_have_text("Принят банком")
    signed_now = signed_documents(bank)
    new_documents = [signed_now[document_id] for document_id in signed_now.keys() - signed_before.keys()]
    assert [document["recipientName"] for document in new_documents] == ["ООО Альфа"]


def test_cancelled_payment_is_not_sent(page: Page, bank: BankDocuments) -> None:
    signed_before = signed_documents(bank)
    open_chat_with_payment_card(page)

    page.locator("[data-test=payment-cancel]").click()

    expect(page.locator("[data-test=payment-status]")).to_have_text("Отменён", timeout=TURN_TIMEOUT_MS)
    expect(page.locator("[data-test=payment-outcome]")).to_have_text(re.compile("не подписан и исполнен не будет"))
    assert signed_documents(bank).keys() == signed_before.keys()


def test_payment_flow_on_phone(browser: Browser, bank: BankDocuments) -> None:
    context = browser.new_context(viewport=PHONE_VIEWPORT, is_mobile=True, has_touch=True)
    page = context.new_page()
    try:
        signed_before = signed_documents(bank)
        open_chat_with_payment_card(page, start_from_landing=True)

        # The on-screen keyboard itself is not emulated: focus only checks the composer stays reachable.
        page.locator("[data-test=message-input]").focus()
        expect_in_viewport(page, "[data-test=send]")
        page.locator("[data-test=payment-confirm]").scroll_into_view_if_needed()
        expect_in_viewport(page, "[data-test=payment-confirm]")
        page.locator("[data-test=payment-confirm]").click()
        dialog = page.locator("[data-test=otp-dialog]")
        otp_input = dialog.locator("[data-test=otp-input]")
        expect(otp_input).to_be_focused()
        otp_input.fill(OTP_CODE)
        expect_in_viewport(page, "[data-test=otp-submit]")
        dialog.locator("[data-test=otp-submit]").click()

        expect(dialog.locator("[data-test=otp-outcome]")).to_contain_text("принят банком", timeout=TURN_TIMEOUT_MS)
        dialog.locator("[data-test=otp-close]").click()
        expect(page.locator("[data-test=payment-status]")).to_have_text("Принят банком")
        assert len(signed_documents(bank).keys() - signed_before.keys()) == 1
    finally:
        leave_module(page)
        context.close()
