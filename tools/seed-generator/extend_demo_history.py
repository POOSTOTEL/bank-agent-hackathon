"""Add payment histories to the four empty profiles in the demo data set."""
import argparse
from dataclasses import replace
from datetime import date
from decimal import Decimal
from pathlib import Path

from seedgen import cli, dataset, generator, history, integrity
from seedgen.banks import SBER
from seedgen.catalog import Catalog, Counterparty, TELECOM_OPERATOR, THETA
from seedgen.documents import EXECUTED
from seedgen.plan import ClientPlan, RegularPayment, Supplier, TELECOM


def plan(balance: str, supplier: str, amount: str, subject: str, agreement: int) -> ClientPlan:
    return ClientPlan(
        balances=(Decimal(balance),),
        regular=(RegularPayment(TELECOM, TELECOM_OPERATOR, 12, Decimal("89.00"), agreement_number=agreement),),
        suppliers=(Supplier((supplier,), Decimal(amount), (subject,), agreement, 6, template=True),),
    )


DEMO_PLANS = {
    2000000023: plan("11040.00", "CP-023", "640.00", "расходные материалы", 823),
    2000000024: plan("8400.00", "CP-006", "950.00", "товары для розницы", 824),
    2000000033: plan("16750.00", "CP-014", "1840.00", "электротехническое оборудование", 833),
    2000000034: plan("73500.00", "CP-015", "6240.00", "кабельную продукцию для производства", 834),
}


def extend(data: dataset.Dataset, today: date) -> dataset.Dataset:
    profiles = []
    new_balances = []
    for profile in data.clients:
        client_id = profile["id"]
        if client_id not in DEMO_PLANS or data.documents.get(client_id):
            continue
        if not profile["accounts"]:
            account = SBER.account(f'{profile["unp"]}0090933')
            profile = {**profile, "accounts": [account]}
            new_balances.append({"clientId": client_id, "accountNumber": account,
                                 "balance": str(DEMO_PLANS[client_id].balances[0])})
        profiles.append(profile)
    directory = tuple(Counterparty(row["counterparty_id"], row["name"], row["unp"], row["account"],
                                   row["bank"], row["bic"]) for row in data.counterparties)
    catalog = Catalog(tuple(profiles), directory, (THETA,))
    planned = history.plan_documents(catalog, DEMO_PLANS, today)
    used_ids = [record["id"] for rows in data.documents.values() for record in rows]
    added = history.number_documents(planned, first_document_id=max(used_ids, default=history.FIRST_DOCUMENT_ID - 1) + 1)
    links = {(row["clientId"], row["counterpartyId"]) for row in data.client_counterparties}
    for profile in profiles:
        client_id = profile["id"]
        links.update((client_id, recipient) for recipient in DEMO_PLANS[client_id].recipients())
    by_id = {profile["id"]: profile for profile in profiles}
    return replace(data, clients=[by_id.get(row["id"], row) for row in data.clients],
                   balances=data.balances + new_balances,
                   client_counterparties=[{"clientId": cid, "counterpartyId": cp} for cid, cp in sorted(links)],
                   documents=dict(sorted((data.documents | added).items())))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--today", type=date.fromisoformat, default=cli.today_at_bank())
    args = parser.parse_args()
    base = generator.generate(args.today, cli.DEFAULT_SOURCE_DIR)
    demo = extend(base, args.today)
    issues = [issue for check in integrity.consistency_checks(demo, frozenset({THETA.unp})) for issue in check.issues]
    missing = [row["id"] for row in demo.clients if not any(
        doc["status"]["id"] == EXECUTED.id for doc in demo.documents.get(row["id"], ()))]
    if issues or missing:
        raise SystemExit("\n".join(issues + [f"No executed payments for {cid}" for cid in missing]))
    dataset.write(demo, args.out)
    print(f"{len(demo.clients)} clients with payment history")
    for cid in DEMO_PLANS:
        print(f"{cid}: {len(demo.documents[cid])} payment documents")


if __name__ == "__main__":
    main()
