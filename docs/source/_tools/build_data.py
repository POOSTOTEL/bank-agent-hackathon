"""Build normalized JSON + compact Markdown from raw converted docs.

python -I -X utf8 build_data.py <raw_dir> <out_dir>
"""
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

RAW, OUT = Path(sys.argv[1]), Path(sys.argv[2])
DATA = OUT / "data"
(DATA / "documents").mkdir(parents=True, exist_ok=True)

SHORT = {
    "COMMON_COLUMNS_DOC_DATE": "docDate",
    "COMMON_COLUMNS_DOC_NUMBER": "docNo",
    "COMMON_COLUMNS_AMOUNT": "amount",
    "COMMON_COLUMNS_CONTRAGENT": "cpName",
    "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER": "cpUnp",
    "COMMON_COLUMNS_CONTRAGENT_ACCOUNT": "cpAccount",
    "COMMON_COLUMNS_CUSTOMER_ACCOUNT": "payerAccount",
    "COMMON_COLUMNS_CUSTOMER_UNP": "payerUnp",
    "PAYMENT_PURPOSE": "purpose",
    "COMMON_COLUMNS_DATE_RECEIVED": "received",
    "COMMON_COLUMNS_DATE_EXECUTION": "executed",
    "COMMON_COLUMNS_DOC_REFERENCE": "reference",
}


def load_json(text):
    start = text.index("{")
    return json.loads(re.sub(r"\bNULL\b", "null", text[start:]))


def dump(path, obj):
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def md_table(header, rows):
    lines = ["| " + " | ".join(header) + " |", "|" + "---|" * len(header)]
    lines += ["| " + " | ".join("" if c is None else str(c) for c in r) + " |" for r in rows]
    return "\n".join(lines)


def parse_md_rows(text):
    rows = []
    for line in text.splitlines():
        if line.startswith("|") and not line.startswith("|---"):
            rows.append([c.strip() for c in line.strip("|").split("|")])
    return rows


clients = load_json((RAW / "Клиенты список.md").read_text(encoding="utf-8"))["clients"]
dump(DATA / "clients.json", clients)

cp_text = (RAW / "Контрагенты список.md").read_text(encoding="utf-8")
counterparties = load_json(cp_text)["counterparties"]
links = [r for r in parse_md_rows(cp_text[: cp_text.index("{")]) if r[0].isdigit()]
dump(DATA / "counterparties.json", counterparties)
dump(DATA / "client_counterparties.json", [{"clientId": int(c), "counterpartyId": cp} for c, cp in links])

balances = [
    {"clientId": int(c), "accountNumber": a, "balance": b}
    for c, a, b in parse_md_rows((RAW / "Балансы счетов.md").read_text(encoding="utf-8"))
    if c.isdigit()
]
dump(DATA / "balances.json", balances)

documents = {}
for path in sorted(RAW.glob("Документы клиента *.md")):
    client_id = int(path.stem.split()[-1])
    documents[client_id] = load_json(path.read_text(encoding="utf-8"))["documents"]
    dump(DATA / "documents" / f"{client_id}.json", documents[client_id])

out = ["# Синтетические данные (компактный вид)", "",
       "Первичный источник - `data/*.json` (исправлен только `NULL` -> `null`). Эта страница генерируется из него.", ""]

out += ["## Клиенты", "", md_table(
    ["id", "name", "unp", "type", "branch", "bic", "chief", "phone", "address", "accounts"],
    [[c["id"], c["name"], c["unp"], f'{c["type"]["id"]}/{c["type"]["nameShort"]}', c["branch"]["id"], c["branch"]["bic"],
      c["contacts"]["chiefName"], c["contacts"]["chiefPhone"],
      f'{c["lawAddress"]["address"].strip()}, {c["lawAddress"]["zip"]}', "<br>".join(c["accounts"])] for c in clients]), ""]

out += ["## Балансы", "", md_table(["clientId", "account", "balance"],
                                  [[b["clientId"], b["accountNumber"], b["balance"]] for b in balances]), ""]

by_cp = defaultdict(list)
for c, cp in links:
    by_cp[cp].append(c)
out += ["## Контрагенты", "", md_table(
    ["id", "name", "unp", "account", "bank", "bic", "clients (по таблице связей)"],
    [[c["counterparty_id"], c["name"], c["unp"], c["account"], c["bank"], c["bic"],
      ", ".join(by_cp.get(c["counterparty_id"], []))] for c in counterparties]), ""]

all_docs = [d for docs in documents.values() for d in docs]
values = defaultdict(Counter)
for d in all_docs:
    for a in d["attributes"]:
        values[a["enumName"]][a["value"]] += 1
constant = {k: next(iter(v)) for k, v in values.items()
            if len(v) == 1 and sum(v.values()) == len(all_docs) and k not in SHORT}
top = {k: Counter(str(d[k]) for d in all_docs) for k in ("docType", "customerCreatorId", "serviceType")}

out += ["## Документы", "", f"Всего {len(all_docs)} документов. Атрибуты, одинаковые во всех документах:",
        ", ".join(f"`{k}`={v}" for k, v in sorted(constant.items())) + ".",
        "Поля верхнего уровня: " + "; ".join(f"`{k}`: {dict(v)}" for k, v in top.items()) + ".", ""]

varying = [k for k in values if k not in constant and k not in SHORT]
cols = ["id", "docDate", "docNo", "amount", "cpName", "cpUnp", "cpAccount", "payerAccount", "purpose",
        "status", "received", "executed"]
for client_id, docs in documents.items():
    name = next((c["name"] for c in clients if c["id"] == client_id), "?")
    out += [f"### {client_id} - {name} ({len(docs)} док.)", ""]
    rows = []
    for d in docs:
        attrs = {a["enumName"]: a["value"] for a in d["attributes"]}
        flat = {SHORT[k]: v for k, v in attrs.items() if k in SHORT}
        flat["id"] = d["id"]
        flat["status"] = f'{d["status"]["id"]} {d["status"]["name"]}'
        if d["status"].get("businessDescription"):
            flat["status"] += f' ({d["status"]["businessDescription"]})'
        extra = [f"{k}={attrs.get(k)}" for k in varying if k in attrs]
        extra += [f"MISSING {k}" for k in constant if k not in attrs]
        extra += ["fav"] if d["isFavorite"] else []
        extra += [f"postClientCreatorId={d.get('postClientCreatorId')}"]
        rows.append([flat.get(c) for c in cols] + ["; ".join(extra)])
    out += [md_table(cols + ["прочее"], rows), ""]

issues = []
client_by_id = {c["id"]: c for c in clients}
known_accounts = {a: c["id"] for c in clients for a in c["accounts"]}
for b in balances:
    owner = client_by_id.get(b["clientId"])
    if owner is None:
        issues.append(f'баланс: клиента {b["clientId"]} нет в списке клиентов')
    elif b["accountNumber"] not in owner["accounts"]:
        issues.append(f'баланс: счёт {b["accountNumber"]} не числится у клиента {b["clientId"]} (его счета: {owner["accounts"]})')
seen = Counter(b["accountNumber"] for b in balances)
issues += [f"баланс: счёт {a} встречается {n} раз у разных клиентов" for a, n in seen.items() if n > 1]
balance_accounts = {(b["clientId"], b["accountNumber"]) for b in balances}
for c in clients:
    for a in c["accounts"]:
        if (c["id"], a) not in balance_accounts:
            issues.append(f'клиент {c["id"]}: для счёта {a} нет баланса')
ids = Counter(c["counterparty_id"] for c in counterparties)
issues += [f"контрагенты: id {i} повторяется {n} раза" for i, n in ids.items() if n > 1]
linked = {cp for _, cp in links}
issues += [f"контрагенты: {i} есть в связях, но нет в справочнике" for i in sorted(linked - set(ids))]
issues += [f"контрагенты: {i} есть в справочнике, но ни к кому не привязан" for i in sorted(set(ids) - linked)]
cp_by_unp = defaultdict(list)
for c in counterparties:
    cp_by_unp[c["unp"]].append(c)
doc_ids = Counter(d["id"] for d in all_docs)
issues += [f"документы: id {i} повторяется {n} раза" for i, n in doc_ids.items() if n > 1]
doc_issues = defaultdict(list)
for client_id, docs in documents.items():
    owner = client_by_id.get(client_id)
    own_cps = {cp for c, cp in links if int(c) == client_id}
    for d in docs:
        a = {x["enumName"]: x["value"] for x in d["attributes"]}
        cp_name, cp_unp = a.get("COMMON_COLUMNS_CONTRAGENT"), a.get("COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER")
        if owner and a.get("COMMON_COLUMNS_CUSTOMER_UNP") != owner["unp"]:
            doc_issues["УНП плательщика не совпадает с УНП клиента"].append(d["id"])
        if owner and a.get("COMMON_COLUMNS_CUSTOMER_ACCOUNT") not in owner["accounts"]:
            doc_issues[f"счёт списания не числится у клиента {client_id}"].append(d["id"])
        matches = cp_by_unp.get(cp_unp, [])
        if not matches:
            doc_issues[f"контрагент {cp_name} / УНП {cp_unp} отсутствует в справочнике"].append(d["id"])
            continue
        if not any(m["counterparty_id"] in own_cps for m in matches):
            doc_issues["контрагент не привязан к клиенту"].append(d["id"])
        if not any(m["name"] == cp_name for m in matches):
            doc_issues["имя контрагента отличается от справочника"].append(d["id"])
        if not any(m["account"] == a.get("COMMON_COLUMNS_CONTRAGENT_ACCOUNT") for m in matches):
            doc_issues[f"счёт контрагента в документе ({a.get('COMMON_COLUMNS_CONTRAGENT_ACCOUNT')}) не совпадает со справочником"].append(d["id"])
issues += [f"документы: {msg}: {', '.join(map(str, ids))}" for msg, ids in doc_issues.items()]


def iban_ok(iban):
    digits = "".join(str(int(ch, 36)) for ch in iban[4:] + iban[:4])
    return len(iban) == 28 and int(digits) % 97 == 1


ibans = set(known_accounts) | {b["accountNumber"] for b in balances} | {c["account"] for c in counterparties}
for d in all_docs:
    for x in d["attributes"]:
        if x["enumName"].endswith("_ACCOUNT"):
            ibans.add(x["value"])
bad = sorted(i for i in ibans if not iban_ok(i))
issues.append(f"IBAN: контрольную сумму mod-97 проходят {len(ibans) - len(bad)} из {len(ibans)} уникальных счетов")

out += ["## Автопроверка целостности", "", f"Найдено расхождений: {len(issues)}.", ""]
out += [f"- {i}" for i in issues]
(OUT / "data.md").write_text("\n".join(out) + "\n", encoding="utf-8")
print(f"clients={len(clients)} counterparties={len(counterparties)} balances={len(balances)} docs={len(all_docs)} issues={len(issues)}")
print("statuses:", dict(Counter(f'{d["status"]["id"]} {d["status"]["name"]}' for d in all_docs)))
