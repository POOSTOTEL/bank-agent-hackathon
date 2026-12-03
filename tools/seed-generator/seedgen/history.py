"""Payment documents of all clients: six months of history and documents that are not executed."""
from collections import defaultdict
from datetime import date, datetime, time, timedelta
from decimal import ROUND_HALF_UP, Decimal

from seedgen import documents, regularity, schedule
from seedgen.catalog import Catalog
from seedgen.dice import Dice
from seedgen.documents import PlannedDocument
from seedgen.plan import ClientPlan, RegularPayment, SpecialDocument, Supplier

FIRST_DOCUMENT_ID = 20095192

_MONTHS = ("январь", "февраль", "март", "апрель", "май", "июнь",
           "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь")
_ONE_OFF_PURPOSES = (
    "Оплата по договору {agreement} за {subject}",
    "Оплата по счету № {invoice} от {invoice_date} за {subject}",
    "Оплата по акту № {invoice} от {invoice_date} за {subject}",
)
_FIRST_BUSINESS_HOUR = 9
_LAST_BUSINESS_HOUR = 17
_MIN_EXECUTION_SECONDS = 90
_MAX_EXECUTION_SECONDS = 200
# Agreements are older than the history; the number scatters their dates over two months.
_MIN_AGREEMENT_AGE_DAYS = 30
_AGREEMENT_DATE_SCATTER_DAYS = 60
_MIN_ONE_OFF_AMOUNT_PERCENT = 50
_MAX_ONE_OFF_AMOUNT_PERCENT = 180
_MIN_INVOICE_NUMBER = 20
_MAX_INVOICE_NUMBER = 480
_MAX_INVOICE_AGE_DAYS = 7
_KOPECK = Decimal("0.01")


def plan_documents(catalog: Catalog, plans: dict[int, ClientPlan], today: date) -> list[PlannedDocument]:
    """Documents of every client that has a plan, not yet numbered."""
    planned: list[PlannedDocument] = []
    for client in catalog.clients:
        plan = plans[client["id"]]
        for payment in plan.regular:
            planned += _regular_payments(client, payment, catalog, today)
        for supplier in plan.suppliers:
            planned += _supplier_payments(client, supplier, catalog, today)
        for position, special in enumerate(plan.special):
            planned.append(_special_document(client, special, position, catalog, today))
    return planned


def number_documents(planned: list[PlannedDocument], *,
                     first_document_id: int = FIRST_DOCUMENT_ID) -> dict[int, list[dict]]:
    """Gives identifiers in the order the bank saw the documents and renders them per client."""
    by_client: dict[int, list[dict]] = defaultdict(list)
    signed_by_client: dict[int, int] = defaultdict(int)
    for offset, document in enumerate(sorted(planned, key=lambda item: (item.created_at, item.client_id))):
        if document.status != documents.DRAFT:
            signed_by_client[document.client_id] += 1
        number = f"{document.created_at.year}{signed_by_client[document.client_id]:03d}"
        by_client[document.client_id].append(documents.render(document, first_document_id + offset, number))
    return dict(sorted(by_client.items()))


def _regular_payments(client: dict, payment: RegularPayment, catalog: Catalog, today: date) -> list[PlannedDocument]:
    first_day, last_day = schedule.history_window(today)
    dice = Dice("regular", client["id"], payment.recipient)
    recipient = catalog.recipient(payment.recipient)
    payer_account = client["accounts"][payment.account_index]
    agreement = None if payment.agreement_number is None else _agreement(payment.agreement_number, first_day)
    days = schedule.monthly_dates(first_day, last_day, payment.day_of_month, dice)
    planned = []
    for day in days:
        amount = _varied(payment.amount, payment.kind.amount_spread_permille, dice)
        purpose = payment.kind.purpose.format(
            period=_period(day, payment.kind.paid_for_previous_month), agreement=agreement)
        requisites = documents.payment_requisites(payer_account, recipient, amount, purpose)
        planned.append(_executed(client, day, requisites, dice, favorite=payment.template and day == days[-1]))
    return planned


def _supplier_payments(client: dict, supplier: Supplier, catalog: Catalog, today: date) -> list[PlannedDocument]:
    first_day, last_day = schedule.history_window(today)
    days, amounts, dice = _occasional_days_and_amounts(client, supplier, first_day, last_day)
    agreement = _agreement(supplier.agreement_number, first_day)
    planned = []
    for position, (day, amount) in enumerate(zip(days, amounts)):
        recipient = catalog.recipient(supplier.recipients[position % len(supplier.recipients)])
        purpose = dice.pick(_ONE_OFF_PURPOSES).format(
            agreement=agreement,
            subject=dice.pick(supplier.subjects),
            invoice=dice.between(_MIN_INVOICE_NUMBER, _MAX_INVOICE_NUMBER),
            invoice_date=documents.bank_date(day - timedelta(days=dice.between(1, _MAX_INVOICE_AGE_DAYS))))
        requisites = documents.payment_requisites(dice.pick(client["accounts"]), recipient, amount, purpose)
        planned.append(_executed(client, day, requisites, dice, favorite=supplier.template and day == days[-1]))
    return planned


def _occasional_days_and_amounts(client: dict, supplier: Supplier, first_day: date,
                                 last_day: date) -> tuple[list[date], list[Decimal], Dice]:
    """Occasional payments must not be mistaken for a regular one, so an unlucky roll is thrown again.

    Returns the dice that made the accepted roll, to continue the same series.
    """
    attempt = 0
    while True:
        dice = Dice("supplier", client["id"], supplier.recipients[0], attempt)
        days = schedule.scattered_dates(first_day, last_day, supplier.payments, dice)
        amounts = [_one_off_amount(supplier, dice) for _ in days]
        if not regularity.contains_regular_run(list(zip(days, amounts))):
            return days, amounts, dice
        attempt += 1


def _special_document(client: dict, special: SpecialDocument, position: int, catalog: Catalog,
                      today: date) -> PlannedDocument:
    created_at = _business_moment(today - timedelta(days=special.days_ago), Dice("special", client["id"], position))
    payer_account = client["accounts"][special.account_index]
    description = None if special.rejection is None else special.rejection.format(account=payer_account)
    return PlannedDocument(client["id"], client["unp"], created_at, special.status,
                           _filled_requisites(special, payer_account, catalog), status_description=description)


def _filled_requisites(special: SpecialDocument, payer_account: str, catalog: Catalog) -> dict[str, str]:
    if special.recipient is None:
        return {}
    recipient = catalog.recipient(special.recipient)
    if special.amount is None or special.purpose is None:
        return documents.recipient_requisites(recipient) | {documents.CUSTOMER_ACCOUNT: payer_account}
    return documents.payment_requisites(payer_account, recipient, special.amount, special.purpose)


def _executed(client: dict, day: date, requisites: dict[str, str], dice: Dice, favorite: bool) -> PlannedDocument:
    received_at = _business_moment(day, dice)
    executed_at = received_at + timedelta(seconds=dice.between(_MIN_EXECUTION_SECONDS, _MAX_EXECUTION_SECONDS))
    return PlannedDocument(client["id"], client["unp"], received_at, documents.EXECUTED, requisites,
                           executed_at=executed_at, favorite=favorite)


def _business_moment(day: date, dice: Dice) -> datetime:
    moment = time(dice.between(_FIRST_BUSINESS_HOUR, _LAST_BUSINESS_HOUR), dice.between(0, 59), dice.between(0, 59))
    return datetime.combine(day, moment)


def _varied(amount: Decimal, spread_permille: int, dice: Dice) -> Decimal:
    factor = Decimal(1000 + dice.between(-spread_permille, spread_permille)) / 1000
    return (amount * factor).quantize(_KOPECK, ROUND_HALF_UP)


def _one_off_amount(supplier: Supplier, dice: Dice) -> Decimal:
    percent = dice.between(_MIN_ONE_OFF_AMOUNT_PERCENT, _MAX_ONE_OFF_AMOUNT_PERCENT)
    return (supplier.typical_amount * percent / 100).quantize(_KOPECK, ROUND_HALF_UP)


def _period(day: date, previous_month: bool) -> str:
    month_start = day.replace(day=1)
    if previous_month:
        month_start = (month_start - timedelta(days=1)).replace(day=1)
    return f"{_MONTHS[month_start.month - 1]} {month_start.year} г."


def _agreement(number: int, history_start: date) -> str:
    signed_on = history_start - timedelta(days=_MIN_AGREEMENT_AGE_DAYS + number % _AGREEMENT_DATE_SCATTER_DAYS)
    return f"№ {number} от {documents.bank_date(signed_on)}"
