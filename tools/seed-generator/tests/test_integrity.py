import unittest
from datetime import date
from decimal import Decimal
from statistics import median

from seedgen import dataset as datasets
from seedgen import integrity
from seedgen.dataset import Dataset
from tests import support
from tests.support import (BELY, KHMURY, NEFTEKHIM, PETROV, POZHSNAB, SHORT_OF_MONEY, TODAY, TRICOLOR, VASIN,
                           paid_to, set_value)


def issues(dataset: Dataset, title_part: str, today: date = TODAY) -> list[str]:
    checks = integrity.consistency_checks(dataset, support.HISTORY_ONLY)
    checks += integrity.coverage_checks(dataset, today, datasets.read(support.ORGANIZERS_DIR),
                                      support.ADDED_CLIENT_IDS)
    matching = [check for check in checks if title_part in check.title]
    assert len(matching) == 1, f"'{title_part}' matches {len(matching)} checks"
    return matching[0].issues


class OrganizersDataTest(unittest.TestCase):
    """The checker must find every kind of discrepancy listed at the end of docs/source/data.md."""

    def setUp(self) -> None:
        self.organizers = datasets.read(support.ORGANIZERS_DIR)

    def test_finds_balances_of_accounts_missing_from_profiles(self) -> None:
        self.assertEqual(issues(self.organizers, "Балансы относятся"), [
            "счёт BY02BPSB30121962750139330011 не числится у клиента 2000000022",
            "счёт BY02BPSB30121962750139330010 не числится у клиента 2000000030",
            "счёт BY03BPSB30121692710539330020 не числится у клиента 2000000030"])

    def test_finds_accounts_listed_for_two_clients(self) -> None:
        found = issues(self.organizers, "один владелец")

        self.assertEqual(len(found), 6)
        self.assertIn("счёт BY02BPSB30121962750139330010 числится сразу у нескольких владельцев: "
                      "клиент 2000000020, клиент 2000000030", found)
        self.assertIn("счёт BY02BPSB30121962750139330011 встречается в таблице балансов 2 раза", found)

    def test_finds_accounts_without_balance(self) -> None:
        self.assertEqual(issues(self.organizers, "есть баланс"), [
            "клиент 2000000022: для счёта BY66BPSB30121962750139330012 нет баланса",
            "клиент 2000000030: для счёта BY12BPSB30121962750139330014 нет баланса",
            "клиент 2000000030: для счёта BY97BPSB30121692710539330022 нет баланса"])

    def test_finds_repeated_counterparty_identifiers(self) -> None:
        self.assertEqual(issues(self.organizers, "уникальны"), ["идентификатор CP-007 повторяется 2 раза",
                                                                 "идентификатор CP-010 повторяется 2 раза"])

    def test_finds_links_to_missing_counterparties(self) -> None:
        self.assertEqual(issues(self.organizers, "Связи клиентов"), ["CP-008 есть в связях, но нет в справочнике",
                                                                     "CP-011 есть в связях, но нет в справочнике"])

    def test_finds_recipient_missing_from_directory_unless_it_is_declared_history_only(self) -> None:
        self.assertEqual(issues(self.organizers, "есть в справочнике клиента"), [
            "получатель ООО Сигма (УНП 200000111) отсутствует в справочнике клиента 2000000031: "
            "документы 20095212, 20095213"])

    def test_finds_recipient_accounts_differing_from_directory(self) -> None:
        found = issues(self.organizers, "совпадают со справочником")

        self.assertEqual(len(found), 11)
        self.assertEqual(found[0], "счёт получателя BY02BPSB30121962750139330000 не совпадает со справочником "
                                   "(УНП 200000103): документы 20095196, 20095197")

    def test_finds_payer_accounts_of_other_clients(self) -> None:
        self.assertEqual(issues(self.organizers, "Счёт списания"), [
            "счёт списания BY02BPSB30121962750139330011 не числится у клиента 2000000022: "
            "документы 20095202, 20095203",
            "счёт списания BY02BPSB30121962750139330010 не числится у клиента 2000000030: "
            "документы 20095204, 20095208",
            "счёт списания BY03BPSB30121692710539330020 не числится у клиента 2000000030: "
            "документы 20095205, 20095209"])

    def test_finds_twelve_accounts_failing_the_checksum(self) -> None:
        found = issues(self.organizers, "IBAN")

        self.assertEqual(len(found), 12)
        self.assertIn("счёт BY02BPSB30121962750139330010 не проходит контрольную сумму mod-97", found)

    def test_finds_empty_mandatory_profile_fields(self) -> None:
        self.assertEqual(issues(self.organizers, "Обязательные поля"), [
            "клиент 2000000024: не заполнено поле type.id", "клиент 2000000034: не заполнено поле branch.bic"])

    def test_finds_what_the_task_adds_to_the_organizers_set(self) -> None:
        today = integrity.latest_document_date(self.organizers)

        self.assertEqual(today, date(2026, 11, 23))
        self.assertEqual(len(issues(self.organizers, "История шести месяцев", today)), 7)
        self.assertIn("документы есть у 6 клиентов, ожидалось 26",
                      issues(self.organizers, "История шести месяцев", today))
        self.assertEqual(issues(self.organizers, "во всех четырёх статусах", today), [
            "нет документов в статусе 'Черновик'", "нет документов в статусе 'Принят банком'",
            "нет документов в статусе 'Отклонен'"])
        self.assertIn("клиент 2000000020: регулярных получателей 0, нужно не меньше 3",
                      issues(self.organizers, "регулярные и разовые", today))
        self.assertEqual(issues(self.organizers, "по два счёта", today), [
            "контрагентов с несколькими записями 2, ожидалось 3",
            "записи с УНП 200000107 имеют один и тот же идентификатор",
            "записи с УНП 200000110 имеют один и тот же идентификатор"])
        self.assertEqual(issues(self.organizers, "только из истории", today), [
            "получателей вне справочника: ООО Тета (УНП 200000108), ООО Сигма (УНП 200000111); "
            "ожидался ровно 1"])
        self.assertEqual(issues(self.organizers, "граничных сценариев", today),
                         ["не найден клиент с остатком меньше регулярных списаний за месяц"])
        self.assertEqual(issues(self.organizers, "нескольких банках", today), [
            "контрагенты обслуживаются в 1 банках, нужно не меньше 3", "нет клиента со счетами в двух банках",
            "ни один клиент банка не указан в справочнике другого клиента"])

    def test_organizers_accounts_belong_to_the_bank_of_their_bic(self) -> None:
        self.assertEqual(issues(self.organizers, "Код банка"), [])
        self.assertEqual(issues(self.organizers, "Клиент банка в справочнике"), [])


class BrokenGeneratedDataTest(unittest.TestCase):
    """Every check must notice the defect it exists for when it is planted into a consistent set."""

    def setUp(self) -> None:
        self.dataset = support.editable_copy(support.generated())

    def test_generated_set_itself_has_no_issues(self) -> None:
        checks = integrity.consistency_checks(self.dataset, support.HISTORY_ONLY)
        checks += integrity.coverage_checks(self.dataset, TODAY, datasets.read(support.ORGANIZERS_DIR),
                                           support.ADDED_CLIENT_IDS)

        self.assertEqual(len(checks), 22)
        self.assertEqual([check.title for check in checks if check.issues], [])

    def test_balance_of_unknown_client(self) -> None:
        self.dataset.balances[0]["clientId"] = 2000000099

        self.assertEqual(issues(self.dataset, "Балансы относятся"),
                         ["клиента 2000000099 из таблицы балансов нет в списке клиентов"])

    def test_counterparty_using_account_of_a_client(self) -> None:
        self.dataset.counterparties[0]["account"] = "BY93BPSB30121962750139330011"

        self.assertEqual(issues(self.dataset, "один владелец"), [
            "счёт BY93BPSB30121962750139330011 числится сразу у нескольких владельцев: клиент 2000000021, "
            "контрагент УНП 200000101"])

    def test_client_of_the_bank_listed_as_counterparty_shares_its_accounts_but_nobody_else_does(self) -> None:
        tricolor_record = self.record("CP-040")
        self.assertEqual(issues(self.dataset, "один владелец"), [])

        tricolor_record["unp"] = "200000101"
        self.assertEqual(issues(self.dataset, "один владелец"), [
            f"счёт {tricolor_record['account']} числится сразу у нескольких владельцев: клиент {TRICOLOR}, "
            f"контрагент УНП 200000101"])

    def test_account_from_another_bank_than_its_bic(self) -> None:
        self.record("CP-001")["bic"] = "ALBEBY2X"
        payment = paid_to(self.dataset, VASIN, "ООО Альфа")[0]
        support.set_value(payment, "COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "GAOMBY2X")

        self.assertEqual(issues(self.dataset, "Код банка"), [
            "запись CP-001: счёт BY02BPSB30121962750139330000 не из банка с БИК ALBEBY2X",
            f"счёт получателя BY02BPSB30121962750139330000 не из банка с БИК GAOMBY2X: документы {payment['id']}"])

    def test_client_of_the_bank_listed_under_another_name_or_account(self) -> None:
        self.record("CP-040")["name"] = "ООО Триколор Текстиль"
        self.record("CP-041")["account"] = "BY02BPSB30121962750139330000"

        self.assertEqual(issues(self.dataset, "Клиент банка в справочнике"), [
            f"запись CP-040: название 'ООО Триколор Текстиль' не совпадает с профилем клиента {TRICOLOR} "
            f"('ООО Триколор')",
            f"запись CP-041: счёт BY02BPSB30121962750139330000 не числится у клиента {TRICOLOR}"])

    def test_one_bank_for_everybody_and_no_client_among_counterparties(self) -> None:
        for record in self.dataset.counterparties:
            record["bic"] = "BPSBBY2X"
        for client in self.dataset.clients:
            client["accounts"] = client["accounts"][:1]
        self.dataset.client_counterparties[:] = [link for link in self.dataset.client_counterparties
                                                 if link["counterpartyId"] not in ("CP-040", "CP-041")]

        self.assertEqual(issues(self.dataset, "нескольких банках"), [
            "контрагенты обслуживаются в 1 банках, нужно не меньше 3", "нет клиента со счетами в двух банках",
            "ни один клиент банка не указан в справочнике другого клиента"])

    def record(self, record_id: str) -> dict:
        return next(record for record in self.dataset.counterparties if record["counterparty_id"] == record_id)

    def test_two_directory_records_with_one_account(self) -> None:
        self.dataset.counterparties[1]["account"] = self.dataset.counterparties[2]["account"]

        self.assertIn("счёт BY98BPSB30121962750139350000 указан в 2 записях справочника",
                      issues(self.dataset, "один владелец"))

    def test_directory_record_linked_to_nobody(self) -> None:
        self.dataset.client_counterparties[:] = [link for link in self.dataset.client_counterparties
                                                 if link["counterpartyId"] != "CP-024"]

        self.assertEqual(issues(self.dataset, "Связи клиентов"),
                         ["CP-024 есть в справочнике, но не привязан ни к одному клиенту"])

    def test_link_of_unknown_client(self) -> None:
        self.dataset.client_counterparties.append({"clientId": 2000000099, "counterpartyId": "CP-001"})

        self.assertEqual(issues(self.dataset, "Связи клиентов"),
                         ["клиента 2000000099 из таблицы связей нет в списке клиентов"])

    def test_recipient_listed_only_for_another_client(self) -> None:
        payment = paid_to(self.dataset, VASIN, "ООО Альфа")[0]
        set_value(payment, "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "200000104")

        self.assertEqual(issues(self.dataset, "есть в справочнике клиента"), [
            f"получатель ООО Альфа (УНП 200000104) отсутствует в справочнике клиента 2000000020: "
            f"документы {payment['id']}"])

    def test_recipient_named_differently_than_in_directory(self) -> None:
        payment = paid_to(self.dataset, VASIN, "ООО Альфа")[0]
        set_value(payment, "COMMON_COLUMNS_CONTRAGENT", "ООО Альфа-Трейд")

        self.assertEqual(issues(self.dataset, "совпадают со справочником"), [
            f"название получателя 'ООО Альфа-Трейд' не совпадает со справочником ('ООО Альфа'): "
            f"документы {payment['id']}"])

    def test_second_account_of_a_counterparty_is_accepted_but_a_third_one_is_not(self) -> None:
        payment = paid_to(self.dataset, NEFTEKHIM, "ООО АСТРА")[0]
        set_value(payment, "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "BY47BPSB30121962750139400000")
        self.assertEqual(issues(self.dataset, "совпадают со справочником"), [])

        set_value(payment, "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "BY02BPSB30121962750139330000")
        self.assertEqual(issues(self.dataset, "совпадают со справочником"), [
            f"счёт получателя BY02BPSB30121962750139330000 не совпадает со справочником (УНП 200000107): "
            f"документы {payment['id']}"])

    def test_history_only_recipient_paid_to_two_accounts(self) -> None:
        set_value(paid_to(self.dataset, NEFTEKHIM, "ООО Тета")[0], "COMMON_COLUMNS_CONTRAGENT_ACCOUNT",
                  "BY02BPSB30121962750139330000")

        self.assertEqual(issues(self.dataset, "совпадают со справочником"), [
            "получатель с УНП 200000108 не из справочника указан с разными счетами: "
            "BY02BPSB30121962750139330000, BY43BPSB30121962750139480000"])

    def test_payer_tax_number_of_another_client(self) -> None:
        payment = self.dataset.documents[PETROV][0]
        set_value(payment, "COMMON_COLUMNS_CUSTOMER_UNP", "791006979")

        self.assertEqual(issues(self.dataset, "Счёт списания"),
                         [f"УНП плательщика не совпадает с профилем клиента 2000000021: документы {payment['id']}"])

    def test_documents_filed_under_unknown_client(self) -> None:
        self.dataset.documents[2000000099] = [self.dataset.documents[PETROV].pop()]

        self.assertEqual(len(issues(self.dataset, "Счёт списания")), 1)
        self.assertIn("клиента 2000000099 нет в списке клиентов", issues(self.dataset, "Счёт списания")[0])

    def test_account_not_matching_the_mask(self) -> None:
        self.dataset.counterparties[0]["account"] = "BY02BPSB3012196275013933000"

        self.assertIn("счёт BY02BPSB3012196275013933000 не соответствует маске белорусского IBAN",
                      issues(self.dataset, "IBAN"))

    def test_renamed_client_and_lost_counterparty(self) -> None:
        self.dataset.clients[0]["name"] = "ИП Васин А. С."
        self.dataset.counterparties[0]["name"] = "ООО Альфа-Трейд"
        for payment in paid_to(self.dataset, VASIN, "ООО Альфа"):
            set_value(payment, "COMMON_COLUMNS_CONTRAGENT", "ООО Альфа-Трейд")

        self.assertEqual(issues(self.dataset, "организаторов сохранены"), [
            "у клиента 2000000020 изменены название или УНП",
            "контрагент организаторов ООО Альфа (УНП 200000101) пропал или переименован"])

    def test_missing_and_extra_clients(self) -> None:
        next(client for client in self.dataset.clients if client["id"] == 2000000034)["id"] = 2000000099

        self.assertEqual(issues(self.dataset, "организаторов сохранены"), [
            "клиента 2000000034 нет в наборе",
            "в наборе появился клиент 2000000099, которого нет у организаторов и среди добавленных"])

    def test_repeated_and_unordered_document_identifiers(self) -> None:
        documents = self.dataset.documents[VASIN]
        documents[1]["id"] = documents[0]["id"]
        documents[3]["id"], documents[2]["id"] = documents[2]["id"], documents[3]["id"]

        found = issues(self.dataset, "по правилам банка")
        self.assertIn(f"идентификатор документа {documents[0]['id']} повторяется", found)
        self.assertIn("документы клиента 2000000020 идут не по возрастанию идентификатора", found)

    def test_wrong_amount_format_status_name_and_reference(self) -> None:
        first, second, third, fourth = self.dataset.documents[VASIN][:4]
        set_value(first, "COMMON_COLUMNS_AMOUNT", "1450")
        set_value(second, "COMMON_COLUMNS_AMOUNT", "0.00")
        third["status"]["name"] = "Проведен"
        set_value(fourth, "COMMON_COLUMNS_DOC_REFERENCE", "IFT0000000000001")

        self.assertEqual(issues(self.dataset, "по правилам банка"), [
            f"документ {first['id']}: сумма 1450 не положительное число с двумя знаками",
            f"документ {second['id']}: сумма 0.00 не положительное число с двумя знаками",
            f"документ {third['id']}: название, значок или цвет статуса не соответствуют его коду",
            f"документ {fourth['id']}: референс не соответствует идентификатору документа"])

    def test_requisites_not_matching_the_status(self) -> None:
        executed = self.dataset.documents[VASIN][0]
        executed["attributes"] = [attribute for attribute in executed["attributes"]
                                  if attribute["enumName"] != "COMMON_COLUMNS_DATE_EXECUTION"]
        accepted, = support.with_status(self.dataset, VASIN, "Принят банком")
        accepted["attributes"].reverse()
        rejected, = support.with_status(self.dataset, PETROV, "Отклонен")
        rejected["status"]["businessDescription"] = None
        draft, = support.with_status(self.dataset, VASIN, "Черновик")
        draft["status"]["businessDescription"] = "Не заполнены обязательные реквизиты: COMMON_COLUMNS_AMOUNT"

        self.assertEqual(sorted(issues(self.dataset, "по правилам банка")), sorted([
            f"документ {executed['id']}: набор реквизитов не соответствует статусу 'Исполнен'",
            f"документ {accepted['id']}: реквизиты идут не в порядке банка или повторяются",
            f"документ {rejected['id']}: у отклонённого документа не указана причина",
            f"документ {draft['id']}: описание статуса черновика не перечисляет незаполненные реквизиты"]))

    def test_unknown_status_code(self) -> None:
        document = self.dataset.documents[VASIN][0]
        document["status"]["id"] = 17099

        self.assertIn(f"документ {document['id']}: неизвестный статус 17099",
                      issues(self.dataset, "по правилам банка"))

    def test_execution_before_reception_and_reception_on_another_day(self) -> None:
        early, moved = self.dataset.documents[VASIN][:2]
        set_value(early, "COMMON_COLUMNS_DATE_EXECUTION", "01.01.2026 00:00:00")
        set_value(moved, "COMMON_COLUMNS_DATE_RECEIVED", "01.01.2026 10:00:00")

        self.assertEqual(issues(self.dataset, "по правилам банка"), [
            f"документ {early['id']}: исполнен раньше, чем поступил в банк",
            f"документ {moved['id']}: дата поступления в банк не совпадает с датой документа"])

    def test_history_checked_against_a_later_day_is_stale(self) -> None:
        found = issues(self.dataset, "История шести месяцев", date(2027, 2, 1))

        self.assertEqual(len(found), 2 * 26)
        self.assertTrue(found[0].startswith("клиент 2000000020: документы вне периода 01.08.2026 - 01.02.2027: "))
        self.assertEqual(found[1], "клиент 2000000020: исполненные платежи не покрывают период "
                                   "01.08.2026 - 31.01.2027")

    def test_history_may_start_a_month_late_but_not_two(self) -> None:
        self.dataset.documents[BELY] = self.executed_outside_month(BELY, "06")
        self.assertEqual(issues(self.dataset, "История шести месяцев"), [])

        self.dataset.documents[BELY] = self.executed_outside_month(BELY, "07")
        self.assertEqual(issues(self.dataset, "История шести месяцев"), [
            "клиент 2000000022: исполненные платежи не покрывают период 01.06.2026 - 30.11.2026"])

    def test_history_must_reach_the_last_month(self) -> None:
        self.dataset.documents[BELY] = self.executed_outside_month(BELY, "11")

        self.assertEqual(issues(self.dataset, "История шести месяцев"), [
            "клиент 2000000022: исполненные платежи не покрывают период 01.06.2026 - 30.11.2026"])

    def executed_outside_month(self, client_id: int, month: str) -> list[dict]:
        return [document for document in self.dataset.documents[client_id]
                if document["status"]["name"] != "Исполнен"
                or support.value(document, "COMMON_COLUMNS_DOC_DATE")[3:5] != month]

    def test_one_more_client_with_documents(self) -> None:
        self.dataset.documents[KHMURY] = []

        self.assertIn("документы есть у 27 клиентов, ожидалось 26", issues(self.dataset, "История шести месяцев"))

    def test_status_that_disappeared(self) -> None:
        for client_id, documents in self.dataset.documents.items():
            self.dataset.documents[client_id] = [document for document in documents
                                                 if document["status"]["name"] != "Отклонен"]

        self.assertEqual(issues(self.dataset, "во всех четырёх статусах"), ["нет документов в статусе 'Отклонен'"])

    def test_client_left_with_two_regular_recipients(self) -> None:
        self.dataset.documents[VASIN] = [document for document in self.dataset.documents[VASIN]
                                         if support.value(document, "COMMON_COLUMNS_CONTRAGENT")
                                         != "ООО Телеком Сфера"]

        self.assertEqual(issues(self.dataset, "регулярные и разовые"),
                         ["клиент 2000000020: регулярных получателей 2, нужно не меньше 3"])

    def test_client_without_occasional_payments(self) -> None:
        self.dataset.documents[BELY] = [document for document in self.dataset.documents[BELY]
                                        if support.value(document, "COMMON_COLUMNS_CONTRAGENT") != "ООО Дзета"]

        self.assertEqual(issues(self.dataset, "регулярные и разовые"), ["клиент 2000000022: нет разовых платежей"])

    def test_occasional_payments_that_look_regular(self) -> None:
        rent = paid_to(self.dataset, BELY, "ООО Складской комплекс Орбита")
        set_value(rent[0], "COMMON_COLUMNS_AMOUNT", "5000.00")

        self.assertEqual(issues(self.dataset, "регулярные и разовые"), [
            "клиент 2000000022: регулярных получателей 2, нужно не меньше 3",
            "клиент 2000000022: разовые платежи получателю с УНП 200000117 похожи на регулярные"])

    def test_too_few_and_too_many_templates(self) -> None:
        for document in self.dataset.documents[PETROV]:
            document["isFavorite"] = False
        for document in self.dataset.documents[BELY][:4]:
            document["isFavorite"] = True

        self.assertEqual(issues(self.dataset, "избранных шаблона"), ["клиент 2000000021: избранных документов 0",
                                                                    "клиент 2000000022: избранных документов 6"])

    def test_one_template_is_not_enough_and_three_are_fine(self) -> None:
        petrov_templates = [document for document in self.dataset.documents[PETROV] if document["isFavorite"]]
        petrov_templates[0]["isFavorite"] = False
        self.dataset.documents[BELY][0]["isFavorite"] = True

        self.assertEqual(issues(self.dataset, "избранных шаблона"), ["клиент 2000000021: избранных документов 1"])

    def test_third_account_and_different_name_of_a_two_account_counterparty(self) -> None:
        self.dataset.counterparties.append({"counterparty_id": "CP-099", "name": "ООО Астра-М", "unp": "200000107",
                                            "account": "BY02BPSB30121962750139330000",
                                            "bank": "ОАО 'СБЕР БАНК' Г.МИНСК", "bic": "BPSBBY2X"})
        self.dataset.client_counterparties.append({"clientId": VASIN, "counterpartyId": "CP-099"})

        self.assertEqual(issues(self.dataset, "по два счёта"), [
            "у контрагента с УНП 200000107 записей 3, ожидалось 2",
            "записи с УНП 200000107 названы по-разному",
            "записи с УНП 200000107 привязаны к разным клиентам"])

    def test_counterparty_that_lost_its_second_account(self) -> None:
        self.dataset.counterparties[:] = [record for record in self.dataset.counterparties
                                          if record["counterparty_id"] != "CP-017"]

        self.assertEqual(issues(self.dataset, "по два счёта"),
                         ["контрагентов с несколькими записями 2, ожидалось 3"])

    def test_two_records_pointing_to_the_same_account(self) -> None:
        records = {record["counterparty_id"]: record for record in self.dataset.counterparties}
        records["CP-016"]["account"] = records["CP-007"]["account"]

        self.assertEqual(issues(self.dataset, "по два счёта"),
                         ["записи с УНП 200000107 указывают на один и тот же счёт"])

    def test_no_history_only_recipient(self) -> None:
        self.dataset.documents[NEFTEKHIM] = [document for document in self.dataset.documents[NEFTEKHIM]
                                             if support.value(document, "COMMON_COLUMNS_CONTRAGENT") != "ООО Тета"]

        self.assertEqual(issues(self.dataset, "только из истории"),
                         ["получателей вне справочника: нет; ожидался ровно 1"])

    def test_no_client_short_of_money(self) -> None:
        for row in self.dataset.balances:
            if row["clientId"] in SHORT_OF_MONEY:
                row["balance"] = "50000.00"

        self.assertEqual(issues(self.dataset, "граничных сценариев"),
                         ["не найден клиент с остатком меньше регулярных списаний за месяц"])

    def test_balance_equal_to_regular_debits_is_not_a_shortage(self) -> None:
        regular = integrity.regular_recipients(self.dataset.documents[BELY])
        monthly_debit = sum(median(amount for _, amount in payments) for payments in regular.values())
        for row in self.dataset.balances:
            if row["clientId"] in SHORT_OF_MONEY and row["clientId"] != BELY:
                row["balance"] = "50000.00"
            if row["clientId"] == BELY:
                row["balance"] = str(monthly_debit)

        self.assertEqual(issues(self.dataset, "граничных сценариев"),
                         ["не найден клиент с остатком меньше регулярных списаний за месяц"])

    def test_balance_a_kopeck_below_regular_debits_is_a_shortage(self) -> None:
        regular = integrity.regular_recipients(self.dataset.documents[BELY])
        monthly_debit = sum(median(amount for _, amount in payments) for payments in regular.values())
        for row in self.dataset.balances:
            if row["clientId"] in SHORT_OF_MONEY and row["clientId"] != BELY:
                row["balance"] = "50000.00"
            if row["clientId"] == BELY:
                row["balance"] = str(monthly_debit - Decimal("0.01"))

        self.assertEqual(issues(self.dataset, "граничных сценариев"), [])

    def test_no_clients_without_accounts_documents_or_directory(self) -> None:
        for client in self.dataset.clients:
            if not client["accounts"]:
                client["accounts"] = ["BY02BPSB30121962750139330000"]
        self.dataset.documents[KHMURY] = []
        self.dataset.documents[POZHSNAB] = []
        self.dataset.documents[2000000024] = []
        self.dataset.documents[2000000034] = []
        self.dataset.client_counterparties.extend({"clientId": client_id, "counterpartyId": "CP-001"}
                                                  for client_id in (POZHSNAB, 2000000024, 2000000034))

        self.assertEqual(issues(self.dataset, "граничных сценариев"), [
            "не найден клиент без счетов", "не найден клиент со счётом, но без документов",
            "не найден клиент со счётом и пустым справочником"])


if __name__ == "__main__":
    unittest.main()
