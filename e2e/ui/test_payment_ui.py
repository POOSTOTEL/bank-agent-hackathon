"""Payment repeat in a real browser: sign-in, request, card, OTP dialog, «Принят банком»; and cancellation."""

import re

import pytest
from playwright.sync_api import Page, expect

from support.scenarios import scenario
from support.stand import EDGE_URL, MODEL_PROFILE, OTP_CODE, BankDocuments

pytestmark = pytest.mark.ui

CLIENT_UNP = "791006979"
TURN_TIMEOUT_MS = 90_000


def open_chat_with_payment_card(page: Page) -> None:
    page.goto(EDGE_URL)
    page.locator("[data-test=client]", has_text=CLIENT_UNP).click()
    page.locator("[data-test=nav-models]").click()
    page.locator("[data-test=chat-profile]").select_option(MODEL_PROFILE)
    page.locator("[data-test=nav-chat]").click()
    page.locator("[data-test=new-chat]").click()
    page.locator("[data-test=message-input]").fill(scenario("repeat-last-payment").utterance)
    page.locator("[data-test=send]").click()
    card = page.locator("[data-test=payment-card]")
    expect(card).to_be_visible(timeout=TURN_TIMEOUT_MS)
    expect(card.locator("[data-test=payment-status]")).to_have_text("Ожидает подтверждения")
    expect(card.locator("[data-test=payment-recipient]")).to_have_text("ООО Альфа")
    expect(card.locator("[data-test=payment-sources]")).to_be_visible()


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
