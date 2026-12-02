"""What every client owns and pays: balances, regular payments, suppliers and documents in special statuses."""
from dataclasses import dataclass
from decimal import Decimal

from seedgen.catalog import (OFFICE_LANDLORD, PAYROLL_BANK, TAX_OFFICE, TELECOM_OPERATOR, THETA,
                             WAREHOUSE_LANDLORD)
from seedgen.documents import ACCEPTED, DRAFT, REJECTED, Status

INSUFFICIENT_FUNDS = "Недостаточно средств на счете {account}"
VAGUE_PURPOSE = "Неверно указано назначение платежа: не указаны номер и дата договора"


@dataclass(frozen=True)
class RegularKind:
    """purpose may use {period} and {agreement}; the amount deviates from the base by at most the spread."""

    purpose: str
    paid_for_previous_month: bool
    amount_spread_permille: int


RENT = RegularKind("Арендная плата за {period} по договору аренды {agreement}", False, 0)
SOLE_PROPRIETOR_TAX = RegularKind("Единый налог с индивидуальных предпринимателей за {period}", True, 40)
VAT = RegularKind("Налог на добавленную стоимость за {period}", True, 40)
TELECOM = RegularKind("Оплата услуг связи за {period} по договору {agreement}", True, 40)
PAYROLL = RegularKind(
    "Перечисление заработной платы за {period} по договору зарплатного проекта {agreement}", True, 30)
SIMPLIFIED_TAX = RegularKind("Налог при упрощенной системе налогообложения за {period}", True, 40)
SOCIAL_INSURANCE = RegularKind("Обязательные страховые взносы в ФСЗН за {period}", True, 30)
UTILITIES = RegularKind("Оплата коммунальных услуг и электроэнергии за {period} по договору {agreement}", True, 40)
LEASE = RegularKind("Лизинговый платеж за {period} по договору лизинга {agreement}", False, 0)
SECURITY_SERVICE = RegularKind("Оплата услуг охраны за {period} по договору {agreement}", False, 0)
SOFTWARE = RegularKind("Абонентская плата за сопровождение программного обеспечения за {period} "
                       "по договору {agreement}", False, 0)


@dataclass(frozen=True)
class RegularPayment:
    """A monthly payment; with template set, the latest one is kept in favourites.

    agreement_number is needed only when the purpose of the kind mentions the agreement.
    """

    kind: RegularKind
    recipient: str
    day_of_month: int
    amount: Decimal
    agreement_number: int | None = None
    account_index: int = 0
    template: bool = False


@dataclass(frozen=True)
class Supplier:
    """A counterparty paid from time to time.

    recipients are directory records (accounts) of one counterparty, paid in turn.
    subjects complete the phrase "оплата за ...".
    """

    recipients: tuple[str, ...]
    typical_amount: Decimal
    subjects: tuple[str, ...]
    agreement_number: int
    payments: int
    template: bool = False


@dataclass(frozen=True)
class SpecialDocument:
    """A document that is not executed. A draft may lack the recipient, the amount and the purpose."""

    status: Status
    days_ago: int
    recipient: str | None = None
    amount: Decimal | None = None
    purpose: str | None = None
    account_index: int = 0
    rejection: str | None = None


@dataclass(frozen=True)
class ClientPlan:
    """balances follow the order of accounts in the profile; directory_only counterparties were never paid."""

    balances: tuple[Decimal, ...] = ()
    regular: tuple[RegularPayment, ...] = ()
    suppliers: tuple[Supplier, ...] = ()
    special: tuple[SpecialDocument, ...] = ()
    directory_only: tuple[str, ...] = ()

    def recipients(self) -> list[str]:
        """Keys of everyone the client pays or keeps in the directory, without repetitions."""
        keys = [payment.recipient for payment in self.regular]
        keys += [key for supplier in self.suppliers for key in supplier.recipients]
        keys += self.directory_only
        return list(dict.fromkeys(keys))


def _byn(amount: str) -> Decimal:
    return Decimal(amount)


CLIENT_PLANS: dict[int, ClientPlan] = {
    2000000020: ClientPlan(
        balances=(_byn("24950.00"), _byn("19830.00")),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 5, _byn("1450.00"), agreement_number=7, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, TAX_OFFICE, 22, _byn("620.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 12, _byn("89.90"), agreement_number=3141,
                           account_index=1, template=True),
        ),
        suppliers=(
            Supplier(("CP-001",), _byn("1250.00"), ("товары",), agreement_number=12, payments=4, template=True),
            Supplier(("CP-002",), _byn("3400.00"), ("услуги",), agreement_number=45, payments=4),
            Supplier(("CP-003",), _byn("4200.00"), ("материалы", "оборудование"), agreement_number=88, payments=3),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient="CP-002", amount=_byn("1950.00"),
                            purpose="Аванс по договору № 45 за услуги", account_index=1),
            SpecialDocument(DRAFT, days_ago=1, recipient="CP-003"),
        ),
    ),
    2000000021: ClientPlan(
        balances=(_byn("36750.00"),),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 7, _byn("1800.00"), agreement_number=11, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, TAX_OFFICE, 22, _byn("940.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 14, _byn("64.50"), agreement_number=2718),
            RegularPayment(PAYROLL, PAYROLL_BANK, 10, _byn("5200.00"), agreement_number=31),
        ),
        suppliers=(
            Supplier(("CP-004",), _byn("2150.00"), ("комплектующие", "доставку"), agreement_number=19, payments=4),
            Supplier(("CP-005",), _byn("5600.00"), ("сырье",), agreement_number=77, payments=4, template=True),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=40, recipient="CP-004", amount=_byn("490.00"),
                            purpose="Оплата за доставку", rejection=VAGUE_PURPOSE),
        ),
    ),
    2000000022: ClientPlan(
        balances=(_byn("18.00"),),
        regular=(
            RegularPayment(RENT, WAREHOUSE_LANDLORD, 3, _byn("950.00"), agreement_number=23, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, TAX_OFFICE, 22, _byn("410.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 15, _byn("45.00"), agreement_number=1618),
        ),
        suppliers=(
            Supplier(("CP-006",), _byn("1780.00"), ("товар", "услуги логистики"), agreement_number=34, payments=5,
                     template=True),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=2, recipient="CP-006", amount=_byn("1780.00"),
                            purpose="Оплата по договору № 34 за товар", rejection=INSUFFICIENT_FUNDS),
            SpecialDocument(ACCEPTED, days_ago=0, recipient="CP-006", amount=_byn("920.40"),
                            purpose="Оплата по договору № 34 за услуги логистики"),
        ),
    ),
    2000000023: ClientPlan(
        balances=(_byn("11040.00"),),
        directory_only=("CP-023", "CP-024"),
    ),
    2000000024: ClientPlan(),
    2000000030: ClientPlan(
        balances=(_byn("118450.00"), _byn("85207.00"), _byn("49800.00"), _byn("178500.00")),
        regular=(
            RegularPayment(RENT, WAREHOUSE_LANDLORD, 6, _byn("12500.00"), agreement_number=58),
            RegularPayment(VAT, TAX_OFFICE, 22, _byn("18400.00"), account_index=1),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 13, _byn("780.00"), agreement_number=4669, account_index=2),
            RegularPayment(PAYROLL, PAYROLL_BANK, 10, _byn("64000.00"), agreement_number=5, account_index=3,
                           template=True),
        ),
        suppliers=(
            Supplier(("CP-007", "CP-016"), _byn("14500.00"), ("химреактивы",), agreement_number=101, payments=5,
                     template=True),
            Supplier((THETA.name,), _byn("28900.00"), ("лабораторное оборудование", "пусконаладочные работы"),
                     agreement_number=215, payments=3),
            Supplier(("CP-009",), _byn("9800.25"), ("тару и упаковку",), agreement_number=62, payments=4,
                     template=True),
            Supplier(("CP-010", "CP-017"), _byn("4350.00"), ("транспортные услуги", "экспедирование грузов"),
                     agreement_number=309, payments=5),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient="CP-009", amount=_byn("5120.00"),
                            purpose="Аванс по спецификации № 4 к договору № 62 за тару и упаковку"),
        ),
    ),
    2000000031: ClientPlan(
        balances=(_byn("85642.00"), _byn("62452.00"), _byn("55200.00")),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 4, _byn("8700.00"), agreement_number=64),
            RegularPayment(VAT, TAX_OFFICE, 22, _byn("11200.00"), account_index=1),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 16, _byn("540.00"), agreement_number=8128, account_index=2,
                           template=True),
            RegularPayment(PAYROLL, PAYROLL_BANK, 9, _byn("41500.00"), agreement_number=9),
        ),
        suppliers=(
            Supplier(("CP-011",), _byn("8240.00"), ("подшипники",), agreement_number=14, payments=4),
            Supplier(("CP-012",), _byn("15900.00"), ("металлопрокат", "крепежные изделия"), agreement_number=78,
                     payments=4),
            Supplier(("CP-013",), _byn("11300.00"), ("автозапчасти",), agreement_number=51, payments=4,
                     template=True),
        ),
        special=(
            SpecialDocument(DRAFT, days_ago=1),
        ),
    ),
    2000000032: ClientPlan(
        balances=(_byn("110.00"), _byn("95.00")),
        regular=(
            RegularPayment(RENT, WAREHOUSE_LANDLORD, 5, _byn("6400.00"), agreement_number=72),
            RegularPayment(VAT, TAX_OFFICE, 22, _byn("9300.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 11, _byn("420.00"), agreement_number=6174, account_index=1),
            RegularPayment(PAYROLL, PAYROLL_BANK, 8, _byn("37800.00"), agreement_number=13, template=True),
        ),
        suppliers=(
            Supplier(("CP-014",), _byn("24600.00"), ("электротехническое оборудование", "монтажные работы"),
                     agreement_number=204, payments=4, template=True),
            Supplier(("CP-015",), _byn("19400.00"), ("кабельную продукцию", "измерительные приборы"),
                     agreement_number=118, payments=4),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=3, recipient="CP-014", amount=_byn("11850.40"),
                            purpose="Оплата по договору № 204 за монтажные работы", rejection=INSUFFICIENT_FUNDS),
            SpecialDocument(ACCEPTED, days_ago=0, recipient="CP-015", amount=_byn("7620.85"),
                            purpose="Оплата по договору № 118 за измерительные приборы", account_index=1),
        ),
    ),
    2000000033: ClientPlan(
        balances=(_byn("16750.00"),),
    ),
    2000000034: ClientPlan(),
}
