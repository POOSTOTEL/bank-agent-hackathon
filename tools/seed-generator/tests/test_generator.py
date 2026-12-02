import tempfile
import unittest
from datetime import date, datetime, timedelta
from decimal import Decimal
from pathlib import Path

from seedgen import dataset as datasets
from seedgen import integrity
from tests import support
from tests.support import (BELY, KHMURY, MINSKENERGO, MOTODETAL, NEFTEKHIM, PETROV, POZHSNAB, SEWING_WORKSHOP,
                           TODAY, TRICOLOR, VASIN, WITHOUT_HISTORY, paid_to, value, with_status)


def issues_of(dataset: datasets.Dataset, today: date) -> list[str]:
    checks = integrity.consistency_checks(dataset, support.HISTORY_ONLY)
    checks += integrity.coverage_checks(dataset, today, datasets.read(support.ORGANIZERS_DIR),
                                      support.ADDED_CLIENT_IDS)
    return [issue for check in checks for issue in check.issues]


def document_day(document: dict) -> date:
    return datetime.strptime(value(document, "COMMON_COLUMNS_DOC_DATE"), "%d.%m.%Y").date()


def amounts(documents: list[dict]) -> list[Decimal]:
    return [Decimal(value(document, "COMMON_COLUMNS_AMOUNT")) for document in documents]


class ReproducibilityTest(unittest.TestCase):

    def test_same_day_gives_the_same_data(self) -> None:
        self.assertEqual(support.generated(), support.generated())

    def test_second_run_writes_identical_files(self) -> None:
        with tempfile.TemporaryDirectory() as first, tempfile.TemporaryDirectory() as second:
            datasets.write(support.generated(), Path(first))
            datasets.write(support.generated(), Path(second))

            names = sorted(path.relative_to(first).as_posix() for path in Path(first).rglob("*.json"))
            with_history = [client["id"] for client in support.generated().clients
                            if client["id"] not in WITHOUT_HISTORY]
            self.assertEqual(names, ["balances.json", "client_counterparties.json", "clients.json",
                                     "counterparties.json",
                                     *(f"documents/{client_id}.json" for client_id in with_history)])
            self.assertEqual(len(names), 4 + 26)
            for name in names:
                self.assertEqual((Path(first) / name).read_bytes(), (Path(second) / name).read_bytes(), name)

    def test_written_files_read_back_as_the_same_data(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            datasets.write(support.generated(), Path(directory))

            self.assertEqual(datasets.read(Path(directory)), support.generated())

    def test_files_use_unix_line_endings_and_keep_cyrillic_readable(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            datasets.write(support.generated(), Path(directory))
            content = (Path(directory) / "counterparties.json").read_bytes()

            self.assertNotIn(b"\r", content)
            self.assertIn("ООО Альфа".encode(), content)
            self.assertTrue(content.endswith(b"]\n"))

    def test_rewriting_removes_documents_of_clients_that_lost_them(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            stale = Path(directory) / "documents" / "2000000033.json"
            stale.parent.mkdir()
            stale.write_text("[]", encoding="utf-8")

            datasets.write(support.generated(), Path(directory))

            self.assertFalse(stale.exists())


class AnyGenerationDayTest(unittest.TestCase):

    def test_set_is_consistent_whatever_the_day_of_generation(self) -> None:
        day = date(2026, 12, 1)
        while day < date(2029, 1, 1):
            with self.subTest(day=day):
                self.assertEqual(issues_of(support.generated(day), day), [])
            day += timedelta(days=11)

    def test_history_moves_with_the_day_of_generation(self) -> None:
        later = support.generated(date(2027, 3, 15))

        days = [document_day(document) for documents in later.documents.values() for document in documents]
        self.assertEqual(max(days), date(2027, 3, 15))
        self.assertGreaterEqual(min(days), date(2026, 9, 15))
        self.assertLess(min(days), date(2026, 9, 25))


class ClientsTest(unittest.TestCase):

    def setUp(self) -> None:
        self.dataset = support.generated()
        self.organizers = datasets.read(support.ORGANIZERS_DIR)

    def test_keeps_organizers_clients_except_for_corrected_fields(self) -> None:
        organizers_count = len(self.organizers.clients)
        for client, original in zip(self.dataset.clients[:organizers_count], self.organizers.clients, strict=True):
            for field in ("id", "name", "unp", "lawAddress", "contacts"):
                self.assertEqual(client[field], original[field])
            self.assertEqual([account[4:] for account in client["accounts"]],
                             [account[4:] for account in original["accounts"]])

    def test_fills_mandatory_fields_the_organizers_left_empty(self) -> None:
        profiles = {client["id"]: client for client in self.dataset.clients}

        self.assertEqual(profiles[2000000024]["type"],
                         {"id": 2, "nameShort": "ИП", "description": "Индивидуальный предприниматель"})
        self.assertEqual(profiles[2000000034]["branch"],
                         {"id": 51, "bic": "BPSBBY2X", "nameBic": "ОАО 'СБЕР БАНК' Г.МИНСК"})
        self.assertEqual(profiles[2000000030]["type"]["id"], 1)

    def test_gives_every_account_its_own_balance(self) -> None:
        self.assertEqual(self.dataset.balances[:4], [
            {"clientId": VASIN, "accountNumber": "BY23BPSB30121962750139330010", "balance": "24950.00"},
            {"clientId": VASIN, "accountNumber": "BY54BPSB30121692710539330020", "balance": "19830.00"},
            {"clientId": PETROV, "accountNumber": "BY93BPSB30121962750139330011", "balance": "36750.00"},
            {"clientId": BELY, "accountNumber": "BY66BPSB30121962750139330012", "balance": "18.00"},
        ])
        self.assertEqual(len(self.dataset.balances), 42)

    def test_leaves_clients_for_edge_scenarios_without_documents(self) -> None:
        self.assertEqual(sorted(self.dataset.documents),
                         [client["id"] for client in self.dataset.clients if client["id"] not in WITHOUT_HISTORY])
        self.assertTrue({VASIN, PETROV, BELY, NEFTEKHIM, MOTODETAL, MINSKENERGO} <= self.dataset.documents.keys())

    def test_adds_twenty_clients_after_the_organizers_ones(self) -> None:
        ids = [client["id"] for client in self.dataset.clients]

        self.assertEqual(ids[10:], list(range(2000000040, 2000000060)))
        self.assertEqual(len({client["name"] for client in self.dataset.clients}), 30)
        self.assertEqual(len({client["unp"] for client in self.dataset.clients}), 30)

    def test_tricolor_has_accounts_in_two_banks_and_its_branch_is_one_of_them(self) -> None:
        tricolor = next(client for client in self.dataset.clients if client["id"] == TRICOLOR)

        self.assertEqual(tricolor["name"], "ООО Триколор")
        self.assertEqual(tricolor["branch"],
                         {"id": 112, "bic": "ALBEBY2X", "nameBic": "ЗАО 'БАНК АЛЬФА И БЕТА' Г.МИНСК"})
        self.assertEqual([account[4:8] for account in tricolor["accounts"]], ["ALBE", "GAOM"])


class DirectoryTest(unittest.TestCase):

    def setUp(self) -> None:
        self.dataset = support.generated()

    def linked_to(self, client_id: int) -> list[str]:
        return [link["counterpartyId"] for link in self.dataset.client_counterparties
                if link["clientId"] == client_id]

    def test_second_accounts_get_their_own_identifiers(self) -> None:
        astra = [record for record in self.dataset.counterparties if record["unp"] == "200000107"]
        omicron = [record for record in self.dataset.counterparties if record["unp"] == "200000110"]

        self.assertEqual([(record["counterparty_id"], record["name"], record["account"]) for record in astra], [
            ("CP-007", "ООО АСТРА", "BY96BPSB30121962750139390000"),
            ("CP-016", "ООО АСТРА", "BY47BPSB30121962750139400000")])
        self.assertEqual([(record["counterparty_id"], record["account"]) for record in omicron], [
            ("CP-010", "BY46BPSB30121962750139420000"), ("CP-017", "BY94BPSB30121962750139430000")])

    def test_directory_is_ordered_by_identifier_without_gaps_left_by_organizers(self) -> None:
        ids = [record["counterparty_id"] for record in self.dataset.counterparties]

        self.assertEqual(ids, sorted(ids))
        self.assertEqual(len(ids), 75)
        self.assertNotIn("CP-008", ids)
        self.assertIn({"counterparty_id": "CP-011", "name": "ООО Сигма", "unp": "200000111",
                       "account": "BY91BPSB30121962750139490000", "bank": "ОАО 'СБЕР БАНК' Г.МИНСК",
                       "bic": "BPSBBY2X"}, self.dataset.counterparties)

    def test_links_follow_what_clients_pay_for(self) -> None:
        self.assertEqual(self.linked_to(VASIN), ["CP-001", "CP-002", "CP-003", "CP-018", "CP-020", "CP-021"])
        self.assertEqual(self.linked_to(NEFTEKHIM), ["CP-007", "CP-009", "CP-010", "CP-016", "CP-017", "CP-019",
                                                     "CP-020", "CP-021", "CP-022"])
        self.assertEqual(self.linked_to(KHMURY), ["CP-023", "CP-024"])
        self.assertEqual(self.linked_to(POZHSNAB), [])

    def test_counterparties_are_served_by_several_banks_and_accounts_carry_the_bank_code(self) -> None:
        banks = {(record["bank"], record["bic"]) for record in self.dataset.counterparties}

        self.assertEqual(banks, {("ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X"),
                                 ("ЗАО 'БАНК АЛЬФА И БЕТА' Г.МИНСК", "ALBEBY2X"),
                                 ("ОАО 'БАНК ГАММА И ОМЕГА' Г.МИНСК", "GAOMBY2X"),
                                 ("ЗАО 'ДВИНА-БАНК' Г.ВИТЕБСК", "DVINBY2X")})
        for record in self.dataset.counterparties:
            self.assertEqual(record["account"][4:8], record["bic"][:4], record["counterparty_id"])

    def test_tricolor_is_a_fabric_supplier_with_its_own_accounts_in_both_banks(self) -> None:
        tricolor = next(client for client in self.dataset.clients if client["id"] == TRICOLOR)
        records = [record for record in self.dataset.counterparties if record["name"] == "ООО Триколор"]

        self.assertEqual([(record["counterparty_id"], record["unp"], record["bic"]) for record in records], [
            ("CP-040", tricolor["unp"], "ALBEBY2X"), ("CP-041", tricolor["unp"], "GAOMBY2X")])
        self.assertEqual([record["account"] for record in records], tricolor["accounts"])
        customers = sorted({link["clientId"] for link in self.dataset.client_counterparties
                            if link["counterpartyId"] in ("CP-040", "CP-041")})
        self.assertEqual(customers, [2000000050, 2000000051, 2000000052, 2000000053])
        self.assertNotIn("CP-040", self.linked_to(TRICOLOR))

    def test_customers_of_tricolor_pay_to_both_its_accounts(self) -> None:
        tricolor = next(client for client in self.dataset.clients if client["id"] == TRICOLOR)
        payments = paid_to(self.dataset, SEWING_WORKSHOP, "ООО Триколор")

        self.assertEqual({value(document, "COMMON_COLUMNS_CONTRAGENT_ACCOUNT") for document in payments},
                         set(tricolor["accounts"]))
        self.assertEqual({value(document, "CONTRAGENT_BANK_NAME") for document in payments},
                         {"ЗАО 'БАНК АЛЬФА И БЕТА' Г.МИНСК", "ОАО 'БАНК ГАММА И ОМЕГА' Г.МИНСК"})

    def test_theta_is_paid_but_never_listed(self) -> None:
        theta_payments = paid_to(self.dataset, NEFTEKHIM, "ООО Тета")

        self.assertEqual(len(theta_payments), 3)
        self.assertEqual({value(document, "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER")
                          for document in theta_payments}, {"200000108"})
        self.assertEqual({value(document, "COMMON_COLUMNS_CONTRAGENT_ACCOUNT") for document in theta_payments},
                         {"BY43BPSB30121962750139480000"})
        self.assertNotIn("200000108", {record["unp"] for record in self.dataset.counterparties})


class HistoryTest(unittest.TestCase):

    def setUp(self) -> None:
        self.dataset = support.generated()

    def test_rent_is_paid_every_month_in_the_same_amount_near_the_same_day(self) -> None:
        rent = paid_to(self.dataset, VASIN, "ООО Бизнес-центр Меридиан")

        self.assertEqual([document_day(document).month for document in rent], [6, 7, 8, 9, 10, 11])
        self.assertTrue(all(4 <= document_day(document).day <= 6 for document in rent))
        self.assertEqual(set(amounts(rent)), {Decimal("1450.00")})
        self.assertEqual(value(rent[0], "PAYMENT_PURPOSE"),
                         "Арендная плата за июнь 2026 г. по договору аренды № 7 от 25.04.2026")

    def test_taxes_vary_a_little_and_are_paid_for_the_previous_month(self) -> None:
        taxes = paid_to(self.dataset, VASIN, "Налоговая инспекция Северного района")

        self.assertEqual(len(taxes), 6)
        self.assertGreater(len(set(amounts(taxes))), 1)
        self.assertTrue(all(Decimal("595.20") <= amount <= Decimal("644.80") for amount in amounts(taxes)))
        self.assertEqual(value(taxes[0], "PAYMENT_PURPOSE"),
                         "Единый налог с индивидуальных предпринимателей за май 2026 г.")

    def test_payment_days_of_a_regular_payment_are_not_all_the_same(self) -> None:
        shifted_series = 0
        for client_id, documents in self.dataset.documents.items():
            for unp in integrity.regular_recipients(documents):
                days = {document_day(document).day for document in documents
                        if value(document, "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER") == unp}
                self.assertLessEqual(max(days) - min(days), 2, (client_id, unp))
                shifted_series += len(days) > 1

        self.assertGreater(shifted_series, 10)

    def test_regular_payments_cover_rent_taxes_telecom_and_payroll(self) -> None:
        purposes = {value(document, "PAYMENT_PURPOSE").split(" за ")[0]
                    for unp, _ in integrity.regular_recipients(self.dataset.documents[PETROV]).items()
                    for document in self.dataset.documents[PETROV]
                    if value(document, "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER") == unp}

        self.assertEqual(purposes, {"Арендная плата", "Единый налог с индивидуальных предпринимателей",
                                    "Оплата услуг связи", "Перечисление заработной платы"})

    def test_both_accounts_of_a_counterparty_are_used_in_history(self) -> None:
        astra_accounts = {value(document, "COMMON_COLUMNS_CONTRAGENT_ACCOUNT")
                          for document in paid_to(self.dataset, NEFTEKHIM, "ООО АСТРА")}

        self.assertEqual(astra_accounts, {"BY96BPSB30121962750139390000", "BY47BPSB30121962750139400000"})

    def test_purposes_are_complete_sentences_without_placeholders(self) -> None:
        for documents in self.dataset.documents.values():
            for document in documents:
                purpose = value(document, "PAYMENT_PURPOSE")
                if purpose is not None:
                    self.assertNotRegex(purpose, r"None|[{}]|  ")

    def test_payer_accounts_of_a_client_with_several_accounts_are_all_used(self) -> None:
        used = {value(document, "COMMON_COLUMNS_CUSTOMER_ACCOUNT") for document in self.dataset.documents[VASIN]}

        self.assertEqual(used, {"BY23BPSB30121962750139330010", "BY54BPSB30121692710539330020"})

    def test_identifiers_grow_with_the_time_the_bank_saw_the_documents(self) -> None:
        every = sorted((document for documents in self.dataset.documents.values() for document in documents),
                       key=lambda document: document["id"])

        self.assertEqual([document["id"] for document in every], list(range(20095192, 20095192 + len(every))))
        self.assertEqual([document_day(document) for document in every],
                         sorted(document_day(document) for document in every))

    def test_numbers_documents_of_a_client_in_order_and_skips_drafts(self) -> None:
        numbers = [value(document, "COMMON_COLUMNS_DOC_NUMBER") for document in self.dataset.documents[VASIN]]

        self.assertEqual(numbers[:3], ["2026001", "2026002", "2026003"])
        self.assertEqual(numbers[-3:], ["2026029", None, "2026030"])


class SpecialDocumentsTest(unittest.TestCase):

    def setUp(self) -> None:
        self.dataset = support.generated()

    def test_accepted_payment_of_today_waits_for_execution(self) -> None:
        accepted, = with_status(self.dataset, VASIN, "Принят банком")

        self.assertEqual(document_day(accepted), TODAY)
        self.assertEqual(value(accepted, "COMMON_COLUMNS_AMOUNT"), "1950.00")
        self.assertEqual(value(accepted, "COMMON_COLUMNS_CONTRAGENT"), "ООО Бета")
        self.assertEqual(value(accepted, "COMMON_COLUMNS_CUSTOMER_ACCOUNT"), "BY54BPSB30121692710539330020")
        self.assertIsNone(value(accepted, "COMMON_COLUMNS_DATE_EXECUTION"))

    def test_payment_rejected_for_lack_of_money_names_the_account(self) -> None:
        rejected, = with_status(self.dataset, BELY, "Отклонен")

        self.assertEqual(document_day(rejected), TODAY - timedelta(days=2))
        self.assertEqual(rejected["status"]["businessDescription"],
                         "Недостаточно средств на счете BY66BPSB30121962750139330012")
        self.assertEqual(value(rejected, "COMMON_COLUMNS_AMOUNT"), "1780.00")

    def test_payment_rejected_for_vague_purpose_keeps_that_purpose(self) -> None:
        rejected, = with_status(self.dataset, PETROV, "Отклонен")

        self.assertEqual(rejected["status"]["businessDescription"],
                         "Неверно указано назначение платежа: не указаны номер и дата договора")
        self.assertEqual(value(rejected, "PAYMENT_PURPOSE"), "Оплата за доставку")

    def test_drafts_are_one_with_recipient_and_one_blank(self) -> None:
        with_recipient, = with_status(self.dataset, VASIN, "Черновик")
        blank, = with_status(self.dataset, MOTODETAL, "Черновик")

        self.assertEqual(value(with_recipient, "COMMON_COLUMNS_CONTRAGENT"), "ООО Гамма")
        self.assertIsNone(value(with_recipient, "COMMON_COLUMNS_AMOUNT"))
        self.assertEqual(len(blank["attributes"]), 3)
        self.assertEqual(document_day(blank), TODAY - timedelta(days=1))

    def test_clients_short_of_money_have_pending_payments_above_their_balance(self) -> None:
        for client_id, balance in ((BELY, Decimal("18.00")), (MINSKENERGO, Decimal("205.00"))):
            accepted, = with_status(self.dataset, client_id, "Принят банком")

            self.assertGreater(Decimal(value(accepted, "COMMON_COLUMNS_AMOUNT")), balance)

    def test_templates_are_latest_payments_of_chosen_series(self) -> None:
        templates = [document for document in self.dataset.documents[VASIN] if document["isFavorite"]]

        self.assertEqual([value(document, "COMMON_COLUMNS_CONTRAGENT") for document in templates],
                         ["ООО Альфа", "ООО Бизнес-центр Меридиан", "ООО Телеком Сфера"])
        for template in templates:
            same_recipient = paid_to(self.dataset, VASIN, value(template, "COMMON_COLUMNS_CONTRAGENT"))
            self.assertEqual(template["id"], max(document["id"] for document in same_recipient
                                                 if document["status"]["name"] == "Исполнен"))


if __name__ == "__main__":
    unittest.main()
