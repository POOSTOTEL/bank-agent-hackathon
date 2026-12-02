"""Grafana is served under /grafana/ of edge for the admin panel: anonymous viewers can read and cannot change."""

import httpx
import pytest

from support.stand import EDGE_URL

GRAFANA = f"{EDGE_URL}/grafana"


@pytest.fixture(scope="module", autouse=True)
def grafana_is_up(http: httpx.Client) -> None:
    try:
        response = http.get(f"{GRAFANA}/api/health")
        healthy = response.status_code == 200 and "database" in response.json()
    except (httpx.HTTPError, ValueError):
        healthy = False
    if not healthy:
        pytest.skip("Grafana is not running: start the stand with --profile observability")


def test_anonymous_viewer_can_read_dashboards(http: httpx.Client) -> None:
    response = http.get(f"{GRAFANA}/api/dashboards/uid/bank-agent-logs")

    assert response.status_code == 200
    assert response.json()["dashboard"]["uid"] == "bank-agent-logs"


def test_anonymous_viewer_cannot_save_dashboards(http: httpx.Client) -> None:
    response = http.post(
        f"{GRAFANA}/api/dashboards/db",
        json={"dashboard": {"title": "intruder", "panels": []}, "overwrite": True},
    )

    assert response.status_code in (401, 403)


def test_login_is_disabled(http: httpx.Client) -> None:
    response = http.post(f"{GRAFANA}/login", json={"user": "admin", "password": "admin"})

    assert response.status_code != 200


def test_grafana_allows_embedding(http: httpx.Client) -> None:
    response = http.get(f"{GRAFANA}/d/bank-agent-services")

    assert response.headers.get("x-frame-options", "").lower() != "deny"


def test_anonymous_user_has_viewer_rights_only(http: httpx.Client) -> None:
    meta = http.get(f"{GRAFANA}/api/dashboards/uid/bank-agent-logs").json()["meta"]

    assert (meta["canSave"], meta["canEdit"], meta["canAdmin"]) == (False, False, False)


def test_explore_is_disabled(http: httpx.Client) -> None:
    settings = http.get(f"{GRAFANA}/api/frontend/settings").json()

    assert settings["exploreEnabled"] is False
