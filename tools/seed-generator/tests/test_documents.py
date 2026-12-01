import unittest
from datetime import datetime
from decimal import Decimal

from seedgen import documents
from seedgen.catalog import Counterparty
from seedgen.documents import PlannedDocument

ALPHA = Counterparty("CP-001", "ООО Альфа", "200000101", "BY02BPSB30121962750139330000")
PAYER_ACCOUNT = "BY23BPSB30121962750139330010"
RECEIVED = datetime(2026, 11, 11, 10, 15, 10)


def planned(status: documents.Status, **overrides: object) -> PlannedDocument:
    fields: dict[str, object] = {
        "client_id": 2000000020,
        "payer_unp": "791006979",
        "created_at": RECEIVED,
        "status": status,
        "requisites": documents.payment_requisites(PAYER_ACCOUNT, ALPHA, Decimal("1250"), "Оплата за товары"),
    }
    fields.update(overrides)
    return PlannedDocument(**fields)


def values(document: dict) -> dict[str, str]:
    return {attribute["enumName"]: attribute["value"] for attribute in document["attributes"]}


class ExecutedDocumentTest(unittest.TestCase):

    def setUp(self) -> None:
        self.document = documents.render(
            planned(documents.EXECUTED, executed_at=datetime(2026, 11, 11, 10, 17, 45), favorite=True),
            document_id=20095192, number="2026112")

    def test_lists_all_requisites_in_the_order_of_the_bank(self) -> None:
        self.assertEqual([attribute["enumName"] for attribute in self.document["attributes"]], [
            "PAYMENT_TYPE", "COMMON_COLUMNS_CUSTOMER_UNP", "CONTRAGENT_BANK_NAME", "PAYMENT_PURPOSE",
            "PAYMENT_URGENCY", "CHARGES_TYPE", "COMMON_COLUMNS_DOC_DATE", "COMMON_COLUMNS_DOC_NUMBER",
            "COMMON_COLUMNS_CUSTOMER_ACCOUNT", "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE", "COMMON_COLUMNS_CONTRAGENT",
            "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "COMMON_COLUMNS_CONTRAGENT_ACCOUNT",
            "COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE",
            "COMMON_COLUMNS_AMOUNT", "COMMON_COLUMNS_DATE_RECEIVED", "COMMON_COLUMNS_DATE_EXECUTION",
            "COMMON_COLUMNS_DOC_REFERENCE"])

    def test_fills_requisites_with_payer_recipient_and_money(self) -> None:
        self.assertEqual(values(self.document), {
            "PAYMENT_TYPE": "1",
            "COMMON_COLUMNS_CUSTOMER_UNP": "791006979",
            "CONTRAGENT_BANK_NAME": "ОАО 'СБЕР БАНК' Г.МИНСК",
            "PAYMENT_PURPOSE": "Оплата за товары",
            "PAYMENT_URGENCY": "21",
            "CHARGES_TYPE": "1",
            "COMMON_COLUMNS_DOC_DATE": "11.11.2026",
            "COMMON_COLUMNS_DOC_NUMBER": "2026112",
            "COMMON_COLUMNS_CUSTOMER_ACCOUNT": PAYER_ACCOUNT,
            "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE": "933",
            "COMMON_COLUMNS_CONTRAGENT": "ООО Альфа",
            "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER": "200000101",
            "COMMON_COLUMNS_CONTRAGENT_ACCOUNT": "BY02BPSB30121962750139330000",
            "COMMON_COLUMNS_CONTRAGENT_BANK_BIC": "BPSBBY2X",
            "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE": "112",
            "COMMON_COLUMNS_AMOUNT": "1250.00",
            "COMMON_COLUMNS_DATE_RECEIVED": "11.11.2026 10:15:10",
            "COMMON_COLUMNS_DATE_EXECUTION": "11.11.2026 10:17:45",
            "COMMON_COLUMNS_DOC_REFERENCE": "IFT0000020095192",
        })

    def test_describes_document_as_the_bank_api_does(self) -> None:
        self.assertEqual(list(self.document), ["id", "attributes", "docType", "status", "customerCreatorId",
                                               "postClientCreatorId", "serviceType", "isFavorite"])
        self.assertEqual(self.document["id"], 20095192)
        self.assertEqual(self.document["docType"], "PAYDOCBY")
        self.assertEqual(self.document["status"], {"id": 17041, "name": "Исполнен", "businessDescription": None,
                                                   "iconName": "Success", "statusColor": "#21A19A"})
        self.assertEqual(self.document["customerCreatorId"], 30700047)
        self.assertEqual(self.document["postClientCreatorId"], 2000000020)
        self.assertEqual(self.document["serviceType"], "MOBILE_CLIENT")
        self.assertIs(self.document["isFavorite"], True)


class UnfinishedDocumentTest(unittest.TestCase):

    def test_accepted_document_is_received_but_not_executed(self) -> None:
        document = documents.render(planned(documents.ACCEPTED), document_id=20095300, number="2026001")

        requisites = values(document)
        self.assertEqual(document["status"], {"id": 17020, "name": "Принят банком", "businessDescription": None,
                                              "iconName": "InProgress", "statusColor": "#2B7DE9"})
        self.assertEqual(requisites["COMMON_COLUMNS_DATE_RECEIVED"], "11.11.2026 10:15:10")
        self.assertNotIn("COMMON_COLUMNS_DATE_EXECUTION", requisites)
        self.assertNotIn("COMMON_COLUMNS_DOC_REFERENCE", requisites)
        self.assertIs(document["isFavorite"], False)

    def test_rejected_document_carries_the_reason(self) -> None:
        document = documents.render(
            planned(documents.REJECTED, status_description="Недостаточно средств на счете " + PAYER_ACCOUNT),
            document_id=20095301, number="2026002")

        self.assertEqual(document["status"], {
            "id": 17050, "name": "Отклонен",
            "businessDescription": "Недостаточно средств на счете " + PAYER_ACCOUNT,
            "iconName": "Error", "statusColor": "#E5484D"})
        self.assertNotIn("COMMON_COLUMNS_DATE_EXECUTION", values(document))

    def test_blank_draft_has_only_requisites_set_by_the_bank(self) -> None:
        document = documents.render(planned(documents.DRAFT, requisites={}), document_id=20095302, number="2026003")

        self.assertEqual(values(document), {"COMMON_COLUMNS_CUSTOMER_UNP": "791006979",
                                            "COMMON_COLUMNS_DOC_DATE": "11.11.2026",
                                            "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE": "933"})
        self.assertEqual(document["status"], {
            "id": 17001, "name": "Черновик",
            "businessDescription": "Не заполнены обязательные реквизиты: PAYMENT_TYPE, CONTRAGENT_BANK_NAME, "
                                   "PAYMENT_PURPOSE, PAYMENT_URGENCY, CHARGES_TYPE, COMMON_COLUMNS_DOC_NUMBER, "
                                   "COMMON_COLUMNS_CUSTOMER_ACCOUNT, COMMON_COLUMNS_CONTRAGENT, "
                                   "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER, "
                                   "COMMON_COLUMNS_CONTRAGENT_ACCOUNT, COMMON_COLUMNS_CONTRAGENT_BANK_BIC, "
                                   "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE, COMMON_COLUMNS_AMOUNT",
            "iconName": "Warning", "statusColor": "#8A8F98"})

    def test_partly_filled_draft_names_only_what_is_missing(self) -> None:
        requisites = documents.recipient_requisites(ALPHA) | {"COMMON_COLUMNS_CUSTOMER_ACCOUNT": PAYER_ACCOUNT}

        document = documents.render(planned(documents.DRAFT, requisites=requisites),
                                    document_id=20095303, number="2026004")

        self.assertEqual(document["status"]["businessDescription"],
                         "Не заполнены обязательные реквизиты: PAYMENT_TYPE, PAYMENT_PURPOSE, PAYMENT_URGENCY, "
                         "CHARGES_TYPE, COMMON_COLUMNS_DOC_NUMBER, COMMON_COLUMNS_AMOUNT")
        self.assertNotIn("COMMON_COLUMNS_DATE_RECEIVED", values(document))


class AmountTest(unittest.TestCase):

    def test_writes_two_digits_after_the_point(self) -> None:
        self.assertEqual(documents.money(Decimal("89.9")), "89.90")
        self.assertEqual(documents.money(Decimal("18")), "18.00")
        self.assertEqual(documents.money(Decimal("7620.85")), "7620.85")

    def test_refuses_to_round_fractions_of_kopeck(self) -> None:
        with self.assertRaises(ValueError):
            documents.money(Decimal("10.005"))


if __name__ == "__main__":
    unittest.main()
