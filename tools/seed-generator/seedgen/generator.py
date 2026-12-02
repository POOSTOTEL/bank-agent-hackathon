"""Assembles the data set from the catalog, the plans of clients and the generated history."""
from datetime import date
from pathlib import Path

from seedgen import added_clients, documents, history
from seedgen import catalog as catalogs
from seedgen.added_plans import ADDED_PLANS
from seedgen.catalog import Catalog
from seedgen.dataset import Dataset
from seedgen.plan import CLIENT_PLANS, ClientPlan

PLANS: dict[int, ClientPlan] = {**CLIENT_PLANS, **ADDED_PLANS}


def generate(today: date, source_dir: Path) -> Dataset:
    """Builds the data set whose history ends on the given day; the same day always gives the same result."""
    catalog = catalogs.load(source_dir).with_added(added_clients.PROFILES, added_clients.DIRECTORY)
    planned = history.plan_documents(catalog, PLANS, today)
    return Dataset(
        clients=list(catalog.clients),
        balances=_balances(catalog, PLANS),
        counterparties=[counterparty.as_directory_record() for counterparty in catalog.directory],
        client_counterparties=_links(catalog, PLANS),
        documents=history.number_documents(planned),
    )


def _balances(catalog: Catalog, plans: dict[int, ClientPlan]) -> list[dict]:
    rows = []
    for client in catalog.clients:
        amounts = plans[client["id"]].balances
        if len(amounts) != len(client["accounts"]):
            raise ValueError(f"Client {client['id']} has {len(client['accounts'])} accounts "
                             f"but {len(amounts)} balances in the plan")
        rows += [{"clientId": client["id"], "accountNumber": account, "balance": documents.money(amount)}
                 for account, amount in zip(client["accounts"], amounts)]
    return rows


def _links(catalog: Catalog, plans: dict[int, ClientPlan]) -> list[dict]:
    links = []
    for client in catalog.clients:
        directory_ids = sorted(counterparty.id
                               for counterparty in map(catalog.recipient, plans[client["id"]].recipients())
                               if counterparty.id is not None)
        links += [{"clientId": client["id"], "counterpartyId": directory_id} for directory_id in directory_ids]
    return links
