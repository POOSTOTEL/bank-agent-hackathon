"""Helpers shared by the browser tests."""

from playwright.sync_api import Page


def leave_module(page: Page) -> None:
    """Signs the client out through the module's back arrow: a client stays busy for other sessions until then."""
    close = page.locator("[data-test=module-close]")
    if close.count() > 0:
        with page.expect_response(lambda response: response.request.method == "DELETE"):
            close.click()
