from collections.abc import Iterator

import pytest
from playwright.sync_api import Page

from support.browser import leave_module as sign_out


@pytest.fixture(autouse=True)
def leave_module(page: Page) -> Iterator[None]:
    yield
    sign_out(page)
