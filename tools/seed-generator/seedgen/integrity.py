"""Checks of a seed directory: internal consistency and coverage of the scenarios the data set is made for."""
import re
from collections import Counter, defaultdict
from collections.abc import Iterator
from dataclasses import dataclass
from datetime import date, datetime, timedelta
from decimal import Decimal
from statistics import median

from seedgen import documents as doc
from seedgen import iban, regularity, schedule
from seedgen.dataset import Dataset

ACTIVE_CLIENTS = 26
MIN_REGULAR_RECIPIENTS = 3
MIN_TEMPLATES = 2
MAX_TEMPLATES = 3
COUNTERPARTIES_WITH_TWO_ACCOUNTS = 3
MIN_BANKS_IN_DIRECTORY = 3
ACCOUNTS_OF_SUCH_COUNTERPARTY = 2
HISTORY_ONLY_RECIPIENTS = 1
# A client with monthly payments has one both in the first and in the last month of the history.
MAX_GAP_AT_HISTORY_EDGE_DAYS = schedule.MAX_MONTHLY_STEP_DAYS

_AMOUNT = re.compile(r"\d+\.\d{2}")
_SIGNED_ATTRIBUTES = frozenset(doc.ATTRIBUTE_ORDER) - {doc.DATE_EXECUTION, doc.DOC_REFERENCE}
_ATTRIBUTES_BY_STATUS = {
    doc.EXECUTED.id: frozenset(doc.ATTRIBUTE_ORDER),
    doc.ACCEPTED.id: _SIGNED_ATTRIBUTES,
    doc.REJECTED.id: _SIGNED_ATTRIBUTES,
}
_STATUSES = (doc.DRAFT, doc.ACCEPTED, doc.EXECUTED, doc.REJECTED)
_MANDATORY_PROFILE_FIELDS = (("name",), ("unp",), ("type", "id"), ("branch", "id"), ("branch", "bic"),
                             ("lawAddress", "address"), ("lawAddress", "country"))


@dataclass(frozen=True)
class Check:
    title: str
    issues: list[str]


def consistency_checks(dataset: Dataset, history_only_unps: frozenset[str]) -> list[Check]:
    """Discrepancies of the kind listed at the end of docs/source/data.md.

    Recipients with the given tax numbers are allowed to be absent from the directory.
    """
    return [
        Check("Балансы относятся к счетам из профилей клиентов", _balances_outside_profiles(dataset)),
        Check("У каждого счёта один владелец", _shared_accounts(dataset)),
        Check("У каждого счёта клиента есть баланс", _accounts_without_balance(dataset)),
        Check("Идентификаторы записей справочника уникальны", _repeated_counterparty_ids(dataset)),
        Check("Связи клиентов со справочником согласованы", _broken_links(dataset)),
        Check("Получатели из документов есть в справочнике клиента",
              _recipients_outside_directory(dataset, history_only_unps)),
        Check("Название и счёт получателя в документах совпадают со справочником",
              _recipients_differing_from_directory(dataset)),
        Check("Счёт списания и УНП плательщика принадлежат клиенту", _foreign_payer_requisites(dataset)),
        Check("Все IBAN проходят маску и контрольную сумму", _invalid_ibans(dataset)),
        Check("Код банка в счёте получателя совпадает с БИК его банка", _accounts_outside_their_bank(dataset)),
        Check("Клиент банка в справочнике указан со своими названием и счетами",
              _clients_listed_with_other_requisites(dataset)),
        Check("Обязательные поля профилей заполнены", _incomplete_profiles(dataset)),
    ]


def coverage_checks(dataset: Dataset, today: date, organizers: Dataset,
                    added_client_ids: frozenset[int]) -> list[Check]:
    """What the synthetic data set must contain; history must end on the given day.

    Clients with the given identifiers are added to the organizers' ones.
    """
    return [
        Check("Клиенты, названия и УНП контрагентов организаторов сохранены",
              _lost_organizers_identities(dataset, organizers, added_client_ids)),
        Check("Документы оформлены по правилам банка", _malformed_documents(dataset)),
        Check(f"История шести месяцев есть у {ACTIVE_CLIENTS} клиентов", _history_gaps(dataset, today)),
        Check("Есть документы во всех четырёх статусах", _missing_statuses(dataset)),
        Check("У активных клиентов есть регулярные и разовые платежи", _payment_pattern_gaps(dataset)),
        Check(f"У активных клиентов {MIN_TEMPLATES}-{MAX_TEMPLATES} избранных шаблона", _template_gaps(dataset)),
        Check("У трёх контрагентов по два счёта под разными идентификаторами", _two_account_gaps(dataset)),
        Check("Один контрагент известен только из истории платежей", _history_only_gaps(dataset)),
        Check("Есть клиенты для граничных сценариев", _edge_client_gaps(dataset)),
        Check("Счета в нескольких банках, клиент банка - контрагент других клиентов", _single_bank_gaps(dataset)),
    ]


def latest_document_date(dataset: Dataset) -> date:
    """The day the set was generated for: documents accepted by the bank are dated by it."""
    return max(_document_date(document) for _, document in _documents(dataset))


def regular_recipients(client_documents: list[dict]) -> dict[str, list[regularity.Payment]]:
    """Executed payments of a client that form a monthly rhythm, by tax number of the recipient."""
    return {unp: payments for unp, payments in _executed_payments(client_documents).items()
            if regularity.is_regular_series(payments)}


def requisites(document: dict) -> dict[str, str]:
    return {attribute["enumName"]: attribute["value"] for attribute in document["attributes"]}


def _documents(dataset: Dataset) -> Iterator[tuple[int, dict]]:
    for client_id, client_documents in dataset.documents.items():
        for document in client_documents:
            yield client_id, document


def _document_date(document: dict) -> date:
    return datetime.strptime(requisites(document)[doc.DOC_DATE], doc.DATE_FORMAT).date()


def _profiles(dataset: Dataset) -> dict[int, dict]:
    return {client["id"]: client for client in dataset.clients}


def _directory_of(dataset: Dataset, client_id: int) -> list[dict]:
    linked = {link["counterpartyId"] for link in dataset.client_counterparties if link["clientId"] == client_id}
    return [record for record in dataset.counterparties if record["counterparty_id"] in linked]


def _executed_payments(client_documents: list[dict]) -> dict[str, list[regularity.Payment]]:
    payments: dict[str, list[regularity.Payment]] = defaultdict(list)
    for document in client_documents:
        if document["status"]["id"] == doc.EXECUTED.id:
            values = requisites(document)
            payments[values[doc.RECIPIENT_UNP]].append((_document_date(document), Decimal(values[doc.AMOUNT])))
    return payments


def _grouped(document_ids_by_issue: dict[str, list[int]]) -> list[str]:
    return [f"{issue}: документы {', '.join(map(str, ids))}" for issue, ids in document_ids_by_issue.items()]


def _balances_outside_profiles(dataset: Dataset) -> list[str]:
    profiles = _profiles(dataset)
    issues = []
    for row in dataset.balances:
        owner = profiles.get(row["clientId"])
        if owner is None:
            issues.append(f"клиента {row['clientId']} из таблицы балансов нет в списке клиентов")
        elif row["accountNumber"] not in owner["accounts"]:
            issues.append(f"счёт {row['accountNumber']} не числится у клиента {row['clientId']}")
    return issues


def _shared_accounts(dataset: Dataset) -> list[str]:
    """A client of the bank may be a counterparty of other clients: the same tax number is the same owner."""
    unps = {client["id"]: client["unp"] for client in dataset.clients}
    owners: dict[str, dict[str, str | None]] = defaultdict(dict)
    for client in dataset.clients:
        for account in client["accounts"]:
            owners[account][f"клиент {client['id']}"] = client["unp"]
    for row in dataset.balances:
        owners[row["accountNumber"]][f"клиент {row['clientId']}"] = unps.get(row["clientId"])
    for record in dataset.counterparties:
        owners[record["account"]][f"контрагент УНП {record['unp']}"] = record["unp"]
    issues = [f"счёт {account} числится сразу у нескольких владельцев: {', '.join(sorted(holders))}"
              for account, holders in owners.items()
              if len(set(holders.values())) > 1 or sum(label.startswith("клиент") for label in holders) > 1]
    rows_per_account = Counter(row["accountNumber"] for row in dataset.balances)
    issues += [f"счёт {account} встречается в таблице балансов {times} раза"
               for account, times in rows_per_account.items() if times > 1]
    records_per_account = Counter(record["account"] for record in dataset.counterparties)
    issues += [f"счёт {account} указан в {times} записях справочника"
               for account, times in records_per_account.items() if times > 1]
    return issues


def _accounts_without_balance(dataset: Dataset) -> list[str]:
    with_balance = {(row["clientId"], row["accountNumber"]) for row in dataset.balances}
    return [f"клиент {client['id']}: для счёта {account} нет баланса"
            for client in dataset.clients for account in client["accounts"]
            if (client["id"], account) not in with_balance]


def _repeated_counterparty_ids(dataset: Dataset) -> list[str]:
    times_by_id = Counter(record["counterparty_id"] for record in dataset.counterparties)
    return [f"идентификатор {record_id} повторяется {times} раза"
            for record_id, times in times_by_id.items() if times > 1]


def _broken_links(dataset: Dataset) -> list[str]:
    profiles = _profiles(dataset)
    directory_ids = {record["counterparty_id"] for record in dataset.counterparties}
    linked_ids = {link["counterpartyId"] for link in dataset.client_counterparties}
    issues = [f"клиента {link['clientId']} из таблицы связей нет в списке клиентов"
              for link in dataset.client_counterparties if link["clientId"] not in profiles]
    issues += [f"{record_id} есть в связях, но нет в справочнике" for record_id in sorted(linked_ids - directory_ids)]
    issues += [f"{record_id} есть в справочнике, но не привязан ни к одному клиенту"
               for record_id in sorted(directory_ids - linked_ids)]
    return issues


def _recipients_outside_directory(dataset: Dataset, history_only_unps: frozenset[str]) -> list[str]:
    found: dict[str, list[int]] = defaultdict(list)
    for client_id, unp, name, document in _unlisted_recipients(dataset):
        if unp not in history_only_unps:
            found[f"получатель {name} (УНП {unp}) отсутствует в справочнике клиента {client_id}"].append(
                document["id"])
    return _grouped(found)


def _unlisted_recipients(dataset: Dataset) -> Iterator[tuple[int, str, str, dict]]:
    """Documents whose recipient is not in the directory of the paying client."""
    for client_id, document in _documents(dataset):
        values = requisites(document)
        listed = {record["unp"] for record in _directory_of(dataset, client_id)}
        if doc.RECIPIENT_UNP in values and values[doc.RECIPIENT_UNP] not in listed:
            yield client_id, values[doc.RECIPIENT_UNP], values.get(doc.RECIPIENT_NAME, "?"), document


def _recipients_differing_from_directory(dataset: Dataset) -> list[str]:
    found: dict[str, list[int]] = defaultdict(list)
    accounts_of_unlisted: dict[str, set[str]] = defaultdict(set)
    for client_id, document in _documents(dataset):
        values = requisites(document)
        records = [record for record in _directory_of(dataset, client_id)
                   if record["unp"] == values.get(doc.RECIPIENT_UNP)]
        account = values.get(doc.RECIPIENT_ACCOUNT)
        if not records:
            if account is not None:
                accounts_of_unlisted[values[doc.RECIPIENT_UNP]].add(account)
            continue
        if account is not None and account not in {record["account"] for record in records}:
            found[f"счёт получателя {account} не совпадает со справочником (УНП {records[0]['unp']})"].append(
                document["id"])
        if values.get(doc.RECIPIENT_NAME) != records[0]["name"]:
            found[f"название получателя '{values.get(doc.RECIPIENT_NAME)}' не совпадает со справочником "
                  f"('{records[0]['name']}')"].append(document["id"])
    issues = _grouped(found)
    issues += [f"получатель с УНП {unp} не из справочника указан с разными счетами: {', '.join(sorted(accounts))}"
               for unp, accounts in accounts_of_unlisted.items() if len(accounts) > 1]
    return issues


def _foreign_payer_requisites(dataset: Dataset) -> list[str]:
    profiles = _profiles(dataset)
    found: dict[str, list[int]] = defaultdict(list)
    for client_id, document in _documents(dataset):
        values = requisites(document)
        owner = profiles.get(client_id)
        if owner is None:
            found[f"клиента {client_id} нет в списке клиентов"].append(document["id"])
            continue
        account = values.get(doc.CUSTOMER_ACCOUNT)
        if account is not None and account not in owner["accounts"]:
            found[f"счёт списания {account} не числится у клиента {client_id}"].append(document["id"])
        if values.get(doc.CUSTOMER_UNP) != owner["unp"]:
            found[f"УНП плательщика не совпадает с профилем клиента {client_id}"].append(document["id"])
    return _grouped(found)


def _invalid_ibans(dataset: Dataset) -> list[str]:
    accounts = {account for client in dataset.clients for account in client["accounts"]}
    accounts |= {row["accountNumber"] for row in dataset.balances}
    accounts |= {record["account"] for record in dataset.counterparties}
    for _, document in _documents(dataset):
        values = requisites(document)
        accounts |= {values[name] for name in (doc.CUSTOMER_ACCOUNT, doc.RECIPIENT_ACCOUNT) if name in values}
    issues = []
    for account in sorted(accounts):
        if not iban.has_belarusian_format(account):
            issues.append(f"счёт {account} не соответствует маске белорусского IBAN")
        elif not iban.has_valid_checksum(account):
            issues.append(f"счёт {account} не проходит контрольную сумму mod-97")
    return issues


def _accounts_outside_their_bank(dataset: Dataset) -> list[str]:
    issues = [f"запись {record['counterparty_id']}: счёт {record['account']} не из банка с БИК {record['bic']}"
              for record in dataset.counterparties
              if record.get("bic") and not _is_account_of_bank(record["account"], record["bic"])]
    found: dict[str, list[int]] = defaultdict(list)
    for _, document in _documents(dataset):
        values = requisites(document)
        account, bic = values.get(doc.RECIPIENT_ACCOUNT), values.get(doc.RECIPIENT_BANK_BIC)
        if account and bic and not _is_account_of_bank(account, bic):
            found[f"счёт получателя {account} не из банка с БИК {bic}"].append(document["id"])
    return issues + _grouped(found)


def _is_account_of_bank(account: str, bic: str) -> bool:
    """The bank code of a Belarusian account repeats the first four letters of the BIC."""
    return account[4:8] == bic[:4]


def _clients_listed_with_other_requisites(dataset: Dataset) -> list[str]:
    clients_by_unp = {client["unp"]: client for client in dataset.clients}
    issues = []
    for record in dataset.counterparties:
        client = clients_by_unp.get(record["unp"])
        if client is None:
            continue
        if record["name"] != client["name"]:
            issues.append(f"запись {record['counterparty_id']}: название '{record['name']}' не совпадает "
                          f"с профилем клиента {client['id']} ('{client['name']}')")
        if record["account"] not in client["accounts"]:
            issues.append(f"запись {record['counterparty_id']}: счёт {record['account']} "
                          f"не числится у клиента {client['id']}")
    return issues


def _incomplete_profiles(dataset: Dataset) -> list[str]:
    issues = []
    for client in dataset.clients:
        for path in _MANDATORY_PROFILE_FIELDS:
            value = client
            for key in path:
                value = (value or {}).get(key)
            if value is None or value == "":
                issues.append(f"клиент {client['id']}: не заполнено поле {'.'.join(path)}")
    return issues


def _lost_organizers_identities(dataset: Dataset, organizers: Dataset, added_client_ids: frozenset[int]) -> list[str]:
    profiles = _profiles(dataset)
    issues = []
    for original in organizers.clients:
        client = profiles.get(original["id"])
        if client is None:
            issues.append(f"клиента {original['id']} нет в наборе")
        elif (client["name"], client["unp"]) != (original["name"], original["unp"]):
            issues.append(f"у клиента {original['id']} изменены название или УНП")
    issues += [f"в наборе появился клиент {client_id}, которого нет у организаторов и среди добавленных"
               for client_id in sorted(profiles.keys() - {original["id"] for original in organizers.clients}
                                       - added_client_ids)]
    kept = {(record["name"], record["unp"]) for record in dataset.counterparties}
    kept |= _document_recipients(dataset)
    wanted = {(record["name"], record["unp"]) for record in organizers.counterparties}
    wanted |= _document_recipients(organizers)
    issues += [f"контрагент организаторов {name} (УНП {unp}) пропал или переименован"
               for name, unp in sorted(wanted - kept)]
    return issues


def _document_recipients(dataset: Dataset) -> set[tuple[str, str]]:
    recipients = set()
    for _, document in _documents(dataset):
        values = requisites(document)
        if doc.RECIPIENT_UNP in values:
            recipients.add((values[doc.RECIPIENT_NAME], values[doc.RECIPIENT_UNP]))
    return recipients


def _malformed_documents(dataset: Dataset) -> list[str]:
    issues = []
    ids = [document["id"] for _, document in _documents(dataset)]
    issues += [f"идентификатор документа {document_id} повторяется"
               for document_id, times in Counter(ids).items() if times > 1]
    for client_id, client_documents in dataset.documents.items():
        client_ids = [document["id"] for document in client_documents]
        if client_ids != sorted(client_ids):
            issues.append(f"документы клиента {client_id} идут не по возрастанию идентификатора")
        dates = [_document_date(document) for document in client_documents]
        if dates != sorted(dates):
            issues.append(f"документы клиента {client_id} идут не по порядку дат")
    for _, document in _documents(dataset):
        issues += [f"документ {document['id']}: {problem}" for problem in _document_problems(document)]
    return issues


def _document_problems(document: dict) -> list[str]:
    values = requisites(document)
    status = document["status"]
    problems = []
    expected_status = next((known for known in _STATUSES if known.id == status["id"]), None)
    if expected_status is None:
        return [f"неизвестный статус {status['id']}"]
    if (status["name"], status["iconName"], status["statusColor"]) != (
            expected_status.name, expected_status.icon, expected_status.color):
        problems.append("название, значок или цвет статуса не соответствуют его коду")
    if [attribute["enumName"] for attribute in document["attributes"]] != [
            name for name in doc.ATTRIBUTE_ORDER if name in values]:
        problems.append("реквизиты идут не в порядке банка или повторяются")
    if doc.AMOUNT in values and not (_AMOUNT.fullmatch(values[doc.AMOUNT]) and Decimal(values[doc.AMOUNT]) > 0):
        problems.append(f"сумма {values[doc.AMOUNT]} не положительное число с двумя знаками")
    if expected_status == doc.DRAFT:
        problems += _draft_problems(values, status)
    else:
        problems += _signed_document_problems(document, values, expected_status)
    return problems


def _draft_problems(values: dict[str, str], status: dict) -> list[str]:
    problems = []
    if status["businessDescription"] != doc.missing_requisites_note(values):
        problems.append("описание статуса черновика не перечисляет незаполненные реквизиты")
    if doc.MISSING_REQUISITES_NOTE == doc.missing_requisites_note(values):
        problems.append("черновик заполнен полностью: такой документ был бы готов к подписанию")
    if doc.DATE_RECEIVED in values or doc.DATE_EXECUTION in values:
        problems.append("у черновика есть дата поступления в банк или исполнения")
    return problems


def _signed_document_problems(document: dict, values: dict[str, str], status: doc.Status) -> list[str]:
    problems = []
    if set(values) != _ATTRIBUTES_BY_STATUS[status.id]:
        problems.append(f"набор реквизитов не соответствует статусу '{status.name}'")
        return problems
    received = datetime.strptime(values[doc.DATE_RECEIVED], doc.DATE_TIME_FORMAT)
    if received.date() != _document_date(document):
        problems.append("дата поступления в банк не совпадает с датой документа")
    if status == doc.EXECUTED:
        if datetime.strptime(values[doc.DATE_EXECUTION], doc.DATE_TIME_FORMAT) < received:
            problems.append("исполнен раньше, чем поступил в банк")
        if values[doc.DOC_REFERENCE] != doc.REFERENCE_FORMAT.format(document["id"]):
            problems.append("референс не соответствует идентификатору документа")
    if status == doc.REJECTED and not document["status"]["businessDescription"]:
        problems.append("у отклонённого документа не указана причина")
    return problems


def _history_gaps(dataset: Dataset, today: date) -> list[str]:
    first_day, last_day = schedule.history_window(today)
    edge = timedelta(days=MAX_GAP_AT_HISTORY_EDGE_DAYS)
    issues = []
    if len(dataset.documents) != ACTIVE_CLIENTS:
        issues.append(f"документы есть у {len(dataset.documents)} клиентов, ожидалось {ACTIVE_CLIENTS}")
    for client_id, client_documents in dataset.documents.items():
        outside = [document["id"] for document in client_documents
                   if not first_day <= _document_date(document) <= today]
        if outside:
            issues.append(f"клиент {client_id}: документы вне периода {doc.bank_date(first_day)} - "
                          f"{doc.bank_date(today)}: {', '.join(map(str, outside))}")
        executed_on = [_document_date(document) for document in client_documents
                       if document["status"]["id"] == doc.EXECUTED.id]
        if not executed_on or min(executed_on) > first_day + edge or max(executed_on) < last_day - edge:
            issues.append(f"клиент {client_id}: исполненные платежи не покрывают период "
                          f"{doc.bank_date(first_day)} - {doc.bank_date(last_day)}")
    return issues


def _missing_statuses(dataset: Dataset) -> list[str]:
    present = {document["status"]["id"] for _, document in _documents(dataset)}
    return [f"нет документов в статусе '{status.name}'" for status in _STATUSES if status.id not in present]


def _payment_pattern_gaps(dataset: Dataset) -> list[str]:
    issues = []
    for client_id, client_documents in dataset.documents.items():
        regular = regular_recipients(client_documents)
        occasional = {unp: payments for unp, payments in _executed_payments(client_documents).items()
                      if unp not in regular}
        if len(regular) < MIN_REGULAR_RECIPIENTS:
            issues.append(f"клиент {client_id}: регулярных получателей {len(regular)}, "
                          f"нужно не меньше {MIN_REGULAR_RECIPIENTS}")
        if not occasional:
            issues.append(f"клиент {client_id}: нет разовых платежей")
        issues += [f"клиент {client_id}: разовые платежи получателю с УНП {unp} похожи на регулярные"
                   for unp, payments in occasional.items() if regularity.contains_regular_run(payments)]
    return issues


def _template_gaps(dataset: Dataset) -> list[str]:
    issues = []
    for client_id, client_documents in dataset.documents.items():
        templates = sum(1 for document in client_documents if document["isFavorite"])
        if not MIN_TEMPLATES <= templates <= MAX_TEMPLATES:
            issues.append(f"клиент {client_id}: избранных документов {templates}")
    return issues


def _two_account_gaps(dataset: Dataset) -> list[str]:
    records_by_unp: dict[str, list[dict]] = defaultdict(list)
    for record in dataset.counterparties:
        records_by_unp[record["unp"]].append(record)
    several = {unp: records for unp, records in records_by_unp.items() if len(records) > 1}
    issues = []
    if len(several) != COUNTERPARTIES_WITH_TWO_ACCOUNTS:
        issues.append(f"контрагентов с несколькими записями {len(several)}, "
                      f"ожидалось {COUNTERPARTIES_WITH_TWO_ACCOUNTS}")
    for unp, records in several.items():
        if len(records) != ACCOUNTS_OF_SUCH_COUNTERPARTY:
            issues.append(f"у контрагента с УНП {unp} записей {len(records)}, "
                          f"ожидалось {ACCOUNTS_OF_SUCH_COUNTERPARTY}")
        if len({record["counterparty_id"] for record in records}) < len(records):
            issues.append(f"записи с УНП {unp} имеют один и тот же идентификатор")
        if len({record["name"] for record in records}) > 1:
            issues.append(f"записи с УНП {unp} названы по-разному")
        if len({record["account"] for record in records}) < len(records):
            issues.append(f"записи с УНП {unp} указывают на один и тот же счёт")
        if len({frozenset(link["clientId"] for link in dataset.client_counterparties
                          if link["counterpartyId"] == record["counterparty_id"]) for record in records}) > 1:
            issues.append(f"записи с УНП {unp} привязаны к разным клиентам")
    return issues


def _history_only_gaps(dataset: Dataset) -> list[str]:
    unlisted = sorted({(unp, name) for _, unp, name, _ in _unlisted_recipients(dataset)})
    if len(unlisted) == HISTORY_ONLY_RECIPIENTS:
        return []
    names = ", ".join(f"{name} (УНП {unp})" for unp, name in unlisted) or "нет"
    return [f"получателей вне справочника: {names}; ожидался ровно {HISTORY_ONLY_RECIPIENTS}"]


def _edge_client_gaps(dataset: Dataset) -> list[str]:
    with_accounts = [client for client in dataset.clients if client["accounts"]]
    found = {
        "клиент с остатком меньше регулярных списаний за месяц": any(
            _total_balance(dataset, client["id"]) < _monthly_regular_debit(dataset, client["id"])
            for client in with_accounts),
        "клиент без счетов": len(with_accounts) < len(dataset.clients),
        "клиент со счётом, но без документов": any(
            client["id"] not in dataset.documents for client in with_accounts),
        "клиент со счётом и пустым справочником": any(
            not _directory_of(dataset, client["id"]) for client in with_accounts),
    }
    return [f"не найден {scenario}" for scenario, present in found.items() if not present]


def _single_bank_gaps(dataset: Dataset) -> list[str]:
    issues = []
    banks = {record["bic"] for record in dataset.counterparties}
    if len(banks) < MIN_BANKS_IN_DIRECTORY:
        issues.append(f"контрагенты обслуживаются в {len(banks)} банках, нужно не меньше {MIN_BANKS_IN_DIRECTORY}")
    if not any(len({account[4:8] for account in client["accounts"]}) > 1 for client in dataset.clients):
        issues.append("нет клиента со счетами в двух банках")
    client_unps = {client["unp"] for client in dataset.clients}
    listed_clients = {record["counterparty_id"] for record in dataset.counterparties if record["unp"] in client_unps}
    if not any(link["counterpartyId"] in listed_clients for link in dataset.client_counterparties):
        issues.append("ни один клиент банка не указан в справочнике другого клиента")
    return issues


def _total_balance(dataset: Dataset, client_id: int) -> Decimal:
    return sum((Decimal(row["balance"]) for row in dataset.balances if row["clientId"] == client_id), Decimal(0))


def _monthly_regular_debit(dataset: Dataset, client_id: int) -> Decimal:
    regular = regular_recipients(dataset.documents.get(client_id, []))
    return sum((median(amount for _, amount in payments) for payments in regular.values()), Decimal(0))
