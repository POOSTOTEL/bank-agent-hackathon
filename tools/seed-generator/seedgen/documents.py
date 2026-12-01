"""Payment documents in the JSON shape of the bank API, which is also the shape of the seed files."""
from collections.abc import Mapping
from dataclasses import dataclass, field
from datetime import date, datetime
from decimal import Decimal

from seedgen.catalog import Counterparty

PAYMENT_TYPE = "PAYMENT_TYPE"
CUSTOMER_UNP = "COMMON_COLUMNS_CUSTOMER_UNP"
RECIPIENT_BANK_NAME = "CONTRAGENT_BANK_NAME"
PURPOSE = "PAYMENT_PURPOSE"
URGENCY = "PAYMENT_URGENCY"
CHARGES_TYPE = "CHARGES_TYPE"
DOC_DATE = "COMMON_COLUMNS_DOC_DATE"
DOC_NUMBER = "COMMON_COLUMNS_DOC_NUMBER"
CUSTOMER_ACCOUNT = "COMMON_COLUMNS_CUSTOMER_ACCOUNT"
CURRENCY_CODE = "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE"
RECIPIENT_NAME = "COMMON_COLUMNS_CONTRAGENT"
RECIPIENT_UNP = "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER"
RECIPIENT_ACCOUNT = "COMMON_COLUMNS_CONTRAGENT_ACCOUNT"
RECIPIENT_BANK_BIC = "COMMON_COLUMNS_CONTRAGENT_BANK_BIC"
RECIPIENT_BANK_COUNTRY = "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE"
AMOUNT = "COMMON_COLUMNS_AMOUNT"
DATE_RECEIVED = "COMMON_COLUMNS_DATE_RECEIVED"
DATE_EXECUTION = "COMMON_COLUMNS_DATE_EXECUTION"
DOC_REFERENCE = "COMMON_COLUMNS_DOC_REFERENCE"

# The order and the read-only set repeat by.bankagent.mock.document.PaymentAttribute;
# GeneratedSeedTest in bank-mock fails if they drift apart.
ATTRIBUTE_ORDER = (
    PAYMENT_TYPE, CUSTOMER_UNP, RECIPIENT_BANK_NAME, PURPOSE, URGENCY, CHARGES_TYPE, DOC_DATE, DOC_NUMBER,
    CUSTOMER_ACCOUNT, CURRENCY_CODE, RECIPIENT_NAME, RECIPIENT_UNP, RECIPIENT_ACCOUNT, RECIPIENT_BANK_BIC,
    RECIPIENT_BANK_COUNTRY, AMOUNT, DATE_RECEIVED, DATE_EXECUTION, DOC_REFERENCE)
READ_ONLY_ATTRIBUTES = frozenset({CUSTOMER_UNP, DATE_RECEIVED, DATE_EXECUTION, DOC_REFERENCE})

DOC_TYPE = "PAYDOCBY"
BYN = "933"
BELARUS = "112"
ORDINARY_PAYMENT_TYPE = "1"
ORDINARY_URGENCY = "21"
CHARGES_PAID_BY_PAYER = "1"
DEMO_USER_ID = 30700047
SERVICE_TYPE = "MOBILE_CLIENT"

DATE_FORMAT = "%d.%m.%Y"
DATE_TIME_FORMAT = "%d.%m.%Y %H:%M:%S"
MISSING_REQUISITES_NOTE = "Не заполнены обязательные реквизиты: "
REFERENCE_FORMAT = "IFT{:013d}"

_KOPECK = Decimal("0.01")


@dataclass(frozen=True)
class Status:
    """Repeats by.bankagent.mock.document.DocumentStatus."""

    id: int
    name: str
    icon: str
    color: str


DRAFT = Status(17001, "Черновик", "Warning", "#8A8F98")
ACCEPTED = Status(17020, "Принят банком", "InProgress", "#2B7DE9")
EXECUTED = Status(17041, "Исполнен", "Success", "#21A19A")
REJECTED = Status(17050, "Отклонен", "Error", "#E5484D")


@dataclass(frozen=True)
class PlannedDocument:
    """A document before the bank has given it an identifier and a number.

    created_at is the moment the bank received the document; for a draft, the moment it was created.
    requisites are the ones the client fills in, except the date and the number.
    """

    client_id: int
    payer_unp: str
    created_at: datetime
    status: Status
    requisites: Mapping[str, str] = field(default_factory=dict)
    executed_at: datetime | None = None
    status_description: str | None = None
    favorite: bool = False


def money(amount: Decimal) -> str:
    """Decimal string with two digits after the point, as the bank API passes amounts."""
    rounded = amount.quantize(_KOPECK)
    if rounded != amount:
        raise ValueError(f"Amount has fractions of a kopeck: {amount}")
    return str(rounded)


def bank_date(day: date) -> str:
    return day.strftime(DATE_FORMAT)


def recipient_requisites(recipient: Counterparty) -> dict[str, str]:
    return {
        RECIPIENT_BANK_NAME: recipient.bank,
        RECIPIENT_NAME: recipient.name,
        RECIPIENT_UNP: recipient.unp,
        RECIPIENT_ACCOUNT: recipient.account,
        RECIPIENT_BANK_BIC: recipient.bic,
        RECIPIENT_BANK_COUNTRY: BELARUS,
    }


def payment_requisites(payer_account: str, recipient: Counterparty, amount: Decimal, purpose: str) -> dict[str, str]:
    """Everything the client fills in to make a document ready to sign."""
    return recipient_requisites(recipient) | {
        PAYMENT_TYPE: ORDINARY_PAYMENT_TYPE,
        PURPOSE: purpose,
        URGENCY: ORDINARY_URGENCY,
        CHARGES_TYPE: CHARGES_PAID_BY_PAYER,
        CUSTOMER_ACCOUNT: payer_account,
        AMOUNT: money(amount),
    }


def render(document: PlannedDocument, document_id: int, number: str) -> dict:
    """Builds the bank API view; a draft stays without the number, as the client has not assigned it yet."""
    values = {
        CUSTOMER_UNP: document.payer_unp,
        DOC_DATE: bank_date(document.created_at.date()),
        CURRENCY_CODE: BYN,
        **document.requisites,
    }
    if document.status != DRAFT:
        values[DOC_NUMBER] = number
        values[DATE_RECEIVED] = document.created_at.strftime(DATE_TIME_FORMAT)
    if document.executed_at is not None:
        values[DATE_EXECUTION] = document.executed_at.strftime(DATE_TIME_FORMAT)
        values[DOC_REFERENCE] = REFERENCE_FORMAT.format(document_id)
    description = missing_requisites_note(values) if document.status == DRAFT else document.status_description
    return {
        "id": document_id,
        "attributes": [{"enumName": name, "value": values[name]} for name in ATTRIBUTE_ORDER if name in values],
        "docType": DOC_TYPE,
        "status": {
            "id": document.status.id,
            "name": document.status.name,
            "businessDescription": description,
            "iconName": document.status.icon,
            "statusColor": document.status.color,
        },
        "customerCreatorId": DEMO_USER_ID,
        "postClientCreatorId": document.client_id,
        "serviceType": SERVICE_TYPE,
        "isFavorite": document.favorite,
    }


def missing_requisites_note(values: Mapping[str, str]) -> str:
    """The text bank-mock puts into a draft status: editable requisites that are still empty."""
    missing = [name for name in ATTRIBUTE_ORDER if name not in READ_ONLY_ATTRIBUTES and name not in values]
    return MISSING_REQUISITES_NOTE + ", ".join(missing)
