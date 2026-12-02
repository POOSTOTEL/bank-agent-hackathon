"""What the added clients own and pay: every one has six months of history in its own trade."""
from decimal import Decimal

from seedgen.added_clients import (ACCOUNTING_SOFTWARE, ALPHA_AND_BETA_PAYROLL, ATELIER, BAKERY,
                                   BUILDING_MATERIALS, CAFE, CAR_SERVICE, CENTRAL_SOCIAL_FUND, CENTRAL_TAX_OFFICE,
                                   CLEANING, DAIRY_FARM, DENTAL_CLINIC, FITNESS_CLUB, FLORIST,
                                   GAMMA_AND_OMEGA_PAYROLL, GROCERY, HOTEL, HOUSING_SERVICE, INDUSTRIAL_PARK,
                                   IT_COMPANY, LEASING, LENINSKY_SOCIAL_FUND, LENINSKY_TAX_OFFICE, LOGISTICS,
                                   MALL_LANDLORD, ONLINE_TELECOM, OPTICIAN, PLUMBER, POWER_SUPPLIER,
                                   PRINTING_HOUSE, SECURITY, SEWING_WORKSHOP, SOZH_LANDLORD, TRICOLOR,
                                   TRICOLOR_IN_ALPHA_AND_BETA, TRICOLOR_IN_GAMMA_AND_OMEGA, UPHOLSTERY)
from seedgen.catalog import OFFICE_LANDLORD, PAYROLL_BANK, TAX_OFFICE, TELECOM_OPERATOR, WAREHOUSE_LANDLORD
from seedgen.documents import ACCEPTED, DRAFT, REJECTED
from seedgen.plan import (INSUFFICIENT_FUNDS, LEASE, PAYROLL, RENT, SECURITY_SERVICE, SIMPLIFIED_TAX,
                          SOCIAL_INSURANCE, SOFTWARE, SOLE_PROPRIETOR_TAX, TELECOM, UTILITIES, VAGUE_PURPOSE, VAT,
                          ClientPlan, RegularPayment, SpecialDocument, Supplier)

YARN = "CP-042"
DYES = "CP-043"
SEWING_EQUIPMENT = "CP-044"
FREIGHT = "CP-045"
FLOUR = "CP-046"
DAIRY = "CP-047"
PACKAGING = "CP-048"
HOSTING = "CP-049"
COMPUTERS = "CP-050"
RECRUITING = "CP-051"
FUEL = "CP-052"
TYRES = "CP-053"
CAR_PARTS = "CP-054"
FLOWERS = "CP-055"
PAPER = "CP-056"
PRINTING_INKS = "CP-057"
DENTAL_SUPPLIES = "CP-058"
MEDICAL_EQUIPMENT = "CP-059"
COFFEE = "CP-060"
CEMENT = "CP-061"
LUMBER = "CP-062"
FITTINGS = "CP-063"
FOAM = "CP-064"
LAUNDRY = "CP-065"
FOOD = "CP-066"
HOUSEHOLD_GOODS = "CP-067"
FODDER = "CP-068"
FARM_MACHINERY = "CP-069"
PLUMBING = "CP-070"
CLEANING_CHEMICALS = "CP-071"
SPORTS_EQUIPMENT = "CP-072"
LENSES = "CP-073"
ADVERTISING = "CP-074"
GROCERIES = "CP-075"
BEVERAGES = "CP-076"

# Customers of ООО Триколор pay it to both accounts in turn.
_TRICOLOR_FABRICS = (TRICOLOR_IN_ALPHA_AND_BETA, TRICOLOR_IN_GAMMA_AND_OMEGA)


def _byn(amount: str) -> Decimal:
    return Decimal(amount)


ADDED_PLANS: dict[int, ClientPlan] = {
    TRICOLOR: ClientPlan(
        balances=(_byn("48300.00"), _byn("21760.00")),
        regular=(
            RegularPayment(RENT, SOZH_LANDLORD, 4, _byn("3200.00"), agreement_number=41, template=True),
            RegularPayment(VAT, LENINSKY_TAX_OFFICE, 22, _byn("4100.00")),
            RegularPayment(SOCIAL_INSURANCE, LENINSKY_SOCIAL_FUND, 15, _byn("2350.00")),
            RegularPayment(PAYROLL, ALPHA_AND_BETA_PAYROLL, 9, _byn("7400.00"), agreement_number=17, template=True),
            RegularPayment(TELECOM, ONLINE_TELECOM, 12, _byn("118.40"), agreement_number=5521, account_index=1),
        ),
        suppliers=(
            Supplier((YARN,), _byn("6200.00"), ("пряжу хлопковую", "пряжу льняную"), agreement_number=36,
                     payments=5, template=True),
            Supplier((DYES,), _byn("2850.00"), ("красители", "текстильные вспомогательные вещества"),
                     agreement_number=52, payments=4),
            Supplier((SEWING_EQUIPMENT,), _byn("9400.00"),
                     ("швейное оборудование", "запасные части к швейным машинам"), agreement_number=8, payments=3),
            Supplier((FREIGHT,), _byn("1350.00"), ("перевозку груза", "экспедирование"), agreement_number=74,
                     payments=5),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=YARN, amount=_byn("3900.00"),
                            purpose="Предоплата по договору № 36 за пряжу хлопковую", account_index=1),
            SpecialDocument(DRAFT, days_ago=1, recipient=FREIGHT),
        ),
    ),
    BAKERY: ClientPlan(
        balances=(_byn("7480.00"),),
        regular=(
            RegularPayment(RENT, MALL_LANDLORD, 3, _byn("1250.00"), agreement_number=112, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, CENTRAL_TAX_OFFICE, 22, _byn("380.00")),
            RegularPayment(UTILITIES, POWER_SUPPLIER, 18, _byn("410.00"), agreement_number=2290),
            RegularPayment(SOCIAL_INSURANCE, CENTRAL_SOCIAL_FUND, 14, _byn("290.00")),
        ),
        suppliers=(
            Supplier((FLOUR,), _byn("1650.00"), ("муку пшеничную", "муку ржаную"), agreement_number=15, payments=6,
                     template=True),
            Supplier((DAIRY,), _byn("780.00"), ("молочную продукцию", "масло сливочное"), agreement_number=27,
                     payments=5),
            Supplier((PACKAGING,), _byn("420.00"), ("упаковку", "бумажные пакеты"), agreement_number=63,
                     payments=3),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=12, recipient=DAIRY, amount=_byn("640.00"),
                            purpose="Оплата за масло", rejection=VAGUE_PURPOSE),
        ),
    ),
    IT_COMPANY: ClientPlan(
        balances=(_byn("152400.00"), _byn("38900.00")),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 5, _byn("5600.00"), agreement_number=88, template=True),
            RegularPayment(VAT, CENTRAL_TAX_OFFICE, 22, _byn("9700.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 8, _byn("46200.00"), agreement_number=44, template=True),
            RegularPayment(SOCIAL_INSURANCE, CENTRAL_SOCIAL_FUND, 15, _byn("15800.00")),
            RegularPayment(SOFTWARE, ACCOUNTING_SOFTWARE, 10, _byn("240.00"), agreement_number=610,
                           account_index=1),
        ),
        suppliers=(
            Supplier((HOSTING,), _byn("2300.00"), ("облачный хостинг", "аренду серверов"), agreement_number=21,
                     payments=5),
            Supplier((COMPUTERS,), _byn("7800.00"), ("ноутбуки", "мониторы", "сетевое оборудование"),
                     agreement_number=39, payments=3),
            Supplier((RECRUITING,), _byn("3600.00"), ("подбор персонала",), agreement_number=7, payments=3),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=COMPUTERS, amount=_byn("6540.00"),
                            purpose="Оплата по договору № 39 за ноутбуки", account_index=1),
            SpecialDocument(DRAFT, days_ago=2),
        ),
    ),
    LOGISTICS: ClientPlan(
        balances=(_byn("64300.00"), _byn("12850.00")),
        regular=(
            RegularPayment(RENT, INDUSTRIAL_PARK, 6, _byn("4800.00"), agreement_number=19),
            RegularPayment(VAT, LENINSKY_TAX_OFFICE, 22, _byn("6300.00")),
            RegularPayment(PAYROLL, GAMMA_AND_OMEGA_PAYROLL, 10, _byn("28700.00"), agreement_number=3,
                           template=True),
            RegularPayment(LEASE, LEASING, 17, _byn("5250.00"), agreement_number=205, account_index=1,
                           template=True),
            RegularPayment(SOCIAL_INSURANCE, LENINSKY_SOCIAL_FUND, 15, _byn("9800.00")),
        ),
        suppliers=(
            Supplier((FUEL,), _byn("8900.00"), ("дизельное топливо",), agreement_number=14, payments=6),
            Supplier((TYRES,), _byn("4600.00"), ("шины", "шиномонтаж"), agreement_number=47, payments=3),
            Supplier((CAR_PARTS,), _byn("2700.00"), ("запасные части", "фильтры и масла"), agreement_number=58,
                     payments=4),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=25, recipient=TYRES, amount=_byn("3100.00"),
                            purpose="Оплата за шины", rejection=VAGUE_PURPOSE),
            SpecialDocument(ACCEPTED, days_ago=0, recipient=FUEL, amount=_byn("7450.00"),
                            purpose="Оплата по договору № 14 за дизельное топливо"),
        ),
    ),
    FLORIST: ClientPlan(
        balances=(_byn("95.00"),),
        regular=(
            RegularPayment(RENT, MALL_LANDLORD, 2, _byn("980.00"), agreement_number=131, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, CENTRAL_TAX_OFFICE, 22, _byn("210.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 13, _byn("38.50"), agreement_number=7714),
        ),
        suppliers=(
            Supplier((FLOWERS,), _byn("1450.00"), ("срезанные цветы", "горшечные растения"), agreement_number=22,
                     payments=6, template=True),
            Supplier((PACKAGING,), _byn("260.00"), ("упаковочную пленку", "флористические материалы"),
                     agreement_number=64, payments=3),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=1, recipient=FLOWERS, amount=_byn("1320.00"),
                            purpose="Оплата по договору № 22 за срезанные цветы", rejection=INSUFFICIENT_FUNDS),
            SpecialDocument(ACCEPTED, days_ago=0, recipient=FLOWERS, amount=_byn("780.00"),
                            purpose="Оплата по договору № 22 за горшечные растения"),
        ),
    ),
    CAR_SERVICE: ClientPlan(
        balances=(_byn("27640.00"),),
        regular=(
            RegularPayment(RENT, INDUSTRIAL_PARK, 7, _byn("2600.00"), agreement_number=23, template=True),
            RegularPayment(SIMPLIFIED_TAX, CENTRAL_TAX_OFFICE, 22, _byn("1450.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 9, _byn("11800.00"), agreement_number=52),
            RegularPayment(UTILITIES, HOUSING_SERVICE, 19, _byn("690.00"), agreement_number=3307),
        ),
        suppliers=(
            Supplier((CAR_PARTS,), _byn("3900.00"), ("автозапчасти", "расходные материалы"), agreement_number=31,
                     payments=6, template=True),
            Supplier((TYRES,), _byn("2400.00"), ("шины",), agreement_number=48, payments=3),
        ),
        special=(
            SpecialDocument(DRAFT, days_ago=0, recipient=CAR_PARTS),
        ),
    ),
    PRINTING_HOUSE: ClientPlan(
        balances=(_byn("41230.00"),),
        regular=(
            RegularPayment(RENT, WAREHOUSE_LANDLORD, 4, _byn("3700.00"), agreement_number=66),
            RegularPayment(VAT, LENINSKY_TAX_OFFICE, 22, _byn("5200.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 10, _byn("17600.00"), agreement_number=71, template=True),
            RegularPayment(UTILITIES, POWER_SUPPLIER, 18, _byn("1340.00"), agreement_number=4410),
            RegularPayment(LEASE, LEASING, 16, _byn("2900.00"), agreement_number=233),
        ),
        suppliers=(
            Supplier((PAPER,), _byn("7200.00"), ("бумагу мелованную", "бумагу офсетную", "картон"),
                     agreement_number=12, payments=6, template=True),
            Supplier((PRINTING_INKS,), _byn("2600.00"), ("краски для офсетной печати", "печатные пластины"),
                     agreement_number=45, payments=4),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=PAPER, amount=_byn("4870.00"),
                            purpose="Оплата по договору № 12 за картон"),
        ),
    ),
    DENTAL_CLINIC: ClientPlan(
        balances=(_byn("58700.00"),),
        regular=(
            RegularPayment(RENT, SOZH_LANDLORD, 5, _byn("4100.00"), agreement_number=57, template=True),
            RegularPayment(SIMPLIFIED_TAX, LENINSKY_TAX_OFFICE, 22, _byn("2300.00")),
            RegularPayment(PAYROLL, ALPHA_AND_BETA_PAYROLL, 8, _byn("21400.00"), agreement_number=26),
            RegularPayment(SECURITY_SERVICE, SECURITY, 12, _byn("360.00"), agreement_number=914),
        ),
        suppliers=(
            Supplier((DENTAL_SUPPLIES,), _byn("3300.00"), ("стоматологические материалы", "имплантаты"),
                     agreement_number=18, payments=6, template=True),
            Supplier((MEDICAL_EQUIPMENT,), _byn("1900.00"),
                     ("техническое обслуживание оборудования", "ремонт стоматологической установки"),
                     agreement_number=9, payments=3),
            Supplier((ADVERTISING,), _byn("850.00"), ("размещение рекламы",), agreement_number=102, payments=3),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=33, recipient=MEDICAL_EQUIPMENT, amount=_byn("1200.00"),
                            purpose="Оплата за ремонт", rejection=VAGUE_PURPOSE),
        ),
    ),
    CAFE: ClientPlan(
        balances=(_byn("9350.00"), _byn("2140.00")),
        regular=(
            RegularPayment(RENT, MALL_LANDLORD, 6, _byn("2100.00"), agreement_number=140, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, CENTRAL_TAX_OFFICE, 22, _byn("520.00")),
            RegularPayment(UTILITIES, POWER_SUPPLIER, 17, _byn("560.00"), agreement_number=5003, account_index=1),
            RegularPayment(TELECOM, ONLINE_TELECOM, 11, _byn("52.90"), agreement_number=6802, account_index=1),
        ),
        suppliers=(
            Supplier((COFFEE,), _byn("1150.00"), ("кофе в зернах", "чай"), agreement_number=33, payments=5,
                     template=True),
            Supplier((DAIRY,), _byn("540.00"), ("молоко", "сливки"), agreement_number=29, payments=6),
            Supplier((FOOD,), _byn("880.00"), ("продукты питания", "кондитерские изделия"), agreement_number=41,
                     payments=4),
            Supplier((BEVERAGES,), _byn("630.00"), ("напитки", "соки"), agreement_number=53, payments=3),
        ),
        special=(
            SpecialDocument(DRAFT, days_ago=3, recipient=COFFEE),
            SpecialDocument(ACCEPTED, days_ago=0, recipient=FOOD, amount=_byn("720.00"),
                            purpose="Оплата по договору № 41 за продукты питания"),
        ),
    ),
    BUILDING_MATERIALS: ClientPlan(
        balances=(_byn("97300.00"), _byn("45600.00")),
        regular=(
            RegularPayment(RENT, INDUSTRIAL_PARK, 3, _byn("6900.00"), agreement_number=12, template=True),
            RegularPayment(VAT, CENTRAL_TAX_OFFICE, 22, _byn("11600.00")),
            RegularPayment(PAYROLL, GAMMA_AND_OMEGA_PAYROLL, 9, _byn("24300.00"), agreement_number=6),
            RegularPayment(LEASE, LEASING, 18, _byn("3800.00"), agreement_number=218, account_index=1),
            RegularPayment(SECURITY_SERVICE, SECURITY, 13, _byn("480.00"), agreement_number=935, account_index=1),
        ),
        suppliers=(
            Supplier((CEMENT,), _byn("14800.00"), ("цемент М500", "сухие строительные смеси"), agreement_number=27,
                     payments=5, template=True),
            Supplier((LUMBER,), _byn("9200.00"), ("пиломатериалы", "доску обрезную"), agreement_number=44,
                     payments=4),
            Supplier((FITTINGS,), _byn("3100.00"), ("крепеж", "метизы"), agreement_number=61, payments=4),
            Supplier((FREIGHT,), _byn("1900.00"), ("доставку стройматериалов",), agreement_number=79, payments=3),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=4, recipient=LUMBER, amount=_byn("7400.00"),
                            purpose="Оплата за пиломатериалы", rejection=VAGUE_PURPOSE),
            SpecialDocument(ACCEPTED, days_ago=0, recipient=CEMENT, amount=_byn("12350.00"),
                            purpose="Оплата по договору № 27 за сухие строительные смеси"),
        ),
    ),
    SEWING_WORKSHOP: ClientPlan(
        balances=(_byn("23480.00"),),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 4, _byn("1700.00"), agreement_number=93, template=True),
            RegularPayment(SIMPLIFIED_TAX, CENTRAL_TAX_OFFICE, 22, _byn("860.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 10, _byn("9600.00"), agreement_number=84),
            RegularPayment(SOCIAL_INSURANCE, CENTRAL_SOCIAL_FUND, 15, _byn("3300.00")),
        ),
        suppliers=(
            Supplier(_TRICOLOR_FABRICS, _byn("4200.00"), ("ткани хлопковые", "ткани костюмные", "трикотажное полотно"),
                     agreement_number=46, payments=6, template=True),
            Supplier((FITTINGS,), _byn("640.00"), ("фурнитуру", "молнии и пуговицы"), agreement_number=65,
                     payments=4),
            Supplier((SEWING_EQUIPMENT,), _byn("2300.00"), ("ремонт швейных машин", "иглы и запасные части"),
                     agreement_number=11, payments=3),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=TRICOLOR_IN_ALPHA_AND_BETA, amount=_byn("3150.00"),
                            purpose="Оплата по договору № 46 за ткани костюмные"),
        ),
    ),
    UPHOLSTERY: ClientPlan(
        balances=(_byn("31900.00"),),
        regular=(
            RegularPayment(RENT, WAREHOUSE_LANDLORD, 6, _byn("2400.00"), agreement_number=101, template=True),
            RegularPayment(VAT, LENINSKY_TAX_OFFICE, 22, _byn("2750.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 8, _byn("12300.00"), agreement_number=95),
            RegularPayment(UTILITIES, HOUSING_SERVICE, 18, _byn("820.00"), agreement_number=6115),
        ),
        suppliers=(
            Supplier(_TRICOLOR_FABRICS, _byn("5100.00"), ("мебельные ткани", "велюр", "рогожку"),
                     agreement_number=53, payments=5, template=True),
            Supplier((FOAM,), _byn("2700.00"), ("поролон", "синтепон"), agreement_number=37, payments=5),
            Supplier((LUMBER,), _byn("2200.00"), ("брус", "фанеру"), agreement_number=71, payments=3),
            Supplier((FITTINGS,), _byn("900.00"), ("мебельную фурнитуру",), agreement_number=66, payments=3),
        ),
        special=(
            SpecialDocument(DRAFT, days_ago=1, recipient=TRICOLOR_IN_GAMMA_AND_OMEGA),
        ),
    ),
    HOTEL: ClientPlan(
        balances=(_byn("74800.00"),),
        regular=(
            RegularPayment(VAT, CENTRAL_TAX_OFFICE, 22, _byn("7800.00")),
            RegularPayment(PAYROLL, GAMMA_AND_OMEGA_PAYROLL, 10, _byn("26500.00"), agreement_number=9,
                           template=True),
            RegularPayment(UTILITIES, HOUSING_SERVICE, 20, _byn("3900.00"), agreement_number=7002),
            RegularPayment(SECURITY_SERVICE, SECURITY, 11, _byn("540.00"), agreement_number=948),
            RegularPayment(TELECOM, ONLINE_TELECOM, 13, _byn("210.00"), agreement_number=7103),
        ),
        suppliers=(
            Supplier(_TRICOLOR_FABRICS, _byn("3600.00"), ("постельное белье", "полотенца", "ткани для штор"),
                     agreement_number=58, payments=4, template=True),
            Supplier((LAUNDRY,), _byn("1450.00"), ("услуги прачечной",), agreement_number=16, payments=5),
            Supplier((FOOD,), _byn("2900.00"), ("продукты для ресторана",), agreement_number=43, payments=5),
            Supplier((HOUSEHOLD_GOODS,), _byn("760.00"), ("моющие средства", "гостиничную косметику"),
                     agreement_number=75, payments=3),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=LAUNDRY, amount=_byn("1380.00"),
                            purpose="Оплата по договору № 16 за услуги прачечной"),
            SpecialDocument(REJECTED, days_ago=18, recipient=HOUSEHOLD_GOODS, amount=_byn("520.00"),
                            purpose="Оплата за моющие средства", rejection=VAGUE_PURPOSE),
        ),
    ),
    ATELIER: ClientPlan(
        balances=(_byn("6420.00"),),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 3, _byn("640.00"), agreement_number=156, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, CENTRAL_TAX_OFFICE, 22, _byn("240.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 12, _byn("29.90"), agreement_number=8833),
        ),
        suppliers=(
            Supplier(_TRICOLOR_FABRICS, _byn("980.00"), ("ткани", "подкладочную ткань"), agreement_number=61,
                     payments=5, template=True),
            Supplier((FITTINGS,), _byn("180.00"), ("швейную фурнитуру",), agreement_number=67, payments=4),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=TRICOLOR_IN_GAMMA_AND_OMEGA, amount=_byn("760.00"),
                            purpose="Оплата по договору № 61 за ткани"),
        ),
    ),
    DAIRY_FARM: ClientPlan(
        balances=(_byn("88200.00"), _byn("16400.00")),
        regular=(
            RegularPayment(LEASE, LEASING, 14, _byn("7600.00"), agreement_number=247, template=True),
            RegularPayment(VAT, TAX_OFFICE, 22, _byn("5400.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 9, _byn("19800.00"), agreement_number=37),
            RegularPayment(UTILITIES, POWER_SUPPLIER, 19, _byn("2650.00"), agreement_number=9120,
                           account_index=1),
        ),
        suppliers=(
            Supplier((FODDER,), _byn("8700.00"), ("комбикорма", "семена кукурузы"), agreement_number=24,
                     payments=5, template=True),
            Supplier((FARM_MACHINERY,), _byn("12400.00"),
                     ("запасные части к технике", "ремонт доильного оборудования"), agreement_number=42, payments=3),
            Supplier((FUEL,), _byn("5300.00"), ("дизельное топливо",), agreement_number=15, payments=4),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=6, recipient=FARM_MACHINERY, amount=_byn("9800.00"),
                            purpose="Оплата за ремонт оборудования", rejection=VAGUE_PURPOSE),
        ),
    ),
    PLUMBER: ClientPlan(
        balances=(_byn("3870.00"),),
        regular=(
            RegularPayment(SOLE_PROPRIETOR_TAX, CENTRAL_TAX_OFFICE, 22, _byn("190.00")),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 14, _byn("24.90"), agreement_number=9051, template=True),
            RegularPayment(LEASE, LEASING, 20, _byn("410.00"), agreement_number=261, template=True),
            RegularPayment(SOCIAL_INSURANCE, CENTRAL_SOCIAL_FUND, 16, _byn("145.00")),
        ),
        suppliers=(
            Supplier((PLUMBING,), _byn("1100.00"), ("сантехнические материалы", "трубы и фитинги"),
                     agreement_number=13, payments=6),
            Supplier((FUEL,), _byn("160.00"), ("топливо",), agreement_number=16, payments=4),
        ),
        special=(
            SpecialDocument(DRAFT, days_ago=0, recipient=PLUMBING),
        ),
    ),
    CLEANING: ClientPlan(
        balances=(_byn("19650.00"),),
        regular=(
            RegularPayment(RENT, OFFICE_LANDLORD, 7, _byn("900.00"), agreement_number=171),
            RegularPayment(SIMPLIFIED_TAX, LENINSKY_TAX_OFFICE, 22, _byn("720.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 11, _byn("13900.00"), agreement_number=118, template=True),
            RegularPayment(LEASE, LEASING, 15, _byn("1150.00"), agreement_number=279),
        ),
        suppliers=(
            Supplier((CLEANING_CHEMICALS,), _byn("1800.00"), ("моющие средства", "дезинфицирующие средства"),
                     agreement_number=28, payments=6, template=True),
            Supplier((HOUSEHOLD_GOODS,), _byn("640.00"), ("уборочный инвентарь", "расходные материалы"),
                     agreement_number=76, payments=4),
            Supplier((ADVERTISING,), _byn("500.00"), ("продвижение в интернете",), agreement_number=103,
                     payments=3),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=CLEANING_CHEMICALS, amount=_byn("1240.00"),
                            purpose="Оплата по договору № 28 за дезинфицирующие средства"),
        ),
    ),
    FITNESS_CLUB: ClientPlan(
        balances=(_byn("34500.00"), _byn("8700.00")),
        regular=(
            RegularPayment(RENT, SOZH_LANDLORD, 2, _byn("5200.00"), agreement_number=63, template=True),
            RegularPayment(SIMPLIFIED_TAX, LENINSKY_TAX_OFFICE, 22, _byn("1650.00")),
            RegularPayment(PAYROLL, ALPHA_AND_BETA_PAYROLL, 9, _byn("14700.00"), agreement_number=32),
            RegularPayment(UTILITIES, POWER_SUPPLIER, 18, _byn("1780.00"), agreement_number=3815, account_index=1),
            RegularPayment(SECURITY_SERVICE, SECURITY, 10, _byn("310.00"), agreement_number=961, account_index=1),
        ),
        suppliers=(
            Supplier((SPORTS_EQUIPMENT,), _byn("6800.00"), ("тренажеры", "спортивный инвентарь"),
                     agreement_number=35, payments=3, template=True),
            Supplier((ADVERTISING,), _byn("1200.00"), ("рекламу в социальных сетях", "наружную рекламу"),
                     agreement_number=104, payments=4),
            Supplier((HOUSEHOLD_GOODS,), _byn("450.00"), ("бытовую химию",), agreement_number=77, payments=3),
        ),
        special=(
            SpecialDocument(REJECTED, days_ago=9, recipient=SPORTS_EQUIPMENT, amount=_byn("9650.00"),
                            purpose="Оплата по договору № 35 за тренажеры", account_index=1,
                            rejection=INSUFFICIENT_FUNDS),
        ),
    ),
    OPTICIAN: ClientPlan(
        balances=(_byn("26300.00"),),
        regular=(
            RegularPayment(RENT, MALL_LANDLORD, 5, _byn("2900.00"), agreement_number=149, template=True),
            RegularPayment(SIMPLIFIED_TAX, CENTRAL_TAX_OFFICE, 22, _byn("1100.00")),
            RegularPayment(PAYROLL, PAYROLL_BANK, 10, _byn("7300.00"), agreement_number=129),
            RegularPayment(TELECOM, ONLINE_TELECOM, 12, _byn("74.00"), agreement_number=9264),
        ),
        suppliers=(
            Supplier((LENSES,), _byn("4100.00"), ("очковые линзы", "контактные линзы"), agreement_number=19,
                     payments=6, template=True),
            Supplier((MEDICAL_EQUIPMENT,), _byn("1600.00"), ("поверку диагностического оборудования",),
                     agreement_number=10, payments=3),
            Supplier((ADVERTISING,), _byn("700.00"), ("рекламную кампанию",), agreement_number=105, payments=3),
            Supplier((COMPUTERS,), _byn("2100.00"), ("кассовое оборудование",), agreement_number=40, payments=3),
        ),
        special=(
            SpecialDocument(DRAFT, days_ago=1, recipient=LENSES),
        ),
    ),
    GROCERY: ClientPlan(
        balances=(_byn("12480.00"),),
        regular=(
            RegularPayment(RENT, WAREHOUSE_LANDLORD, 5, _byn("1100.00"), agreement_number=188, template=True),
            RegularPayment(SOLE_PROPRIETOR_TAX, TAX_OFFICE, 22, _byn("460.00")),
            RegularPayment(UTILITIES, HOUSING_SERVICE, 17, _byn("380.00"), agreement_number=1209),
            RegularPayment(TELECOM, TELECOM_OPERATOR, 11, _byn("33.50"), agreement_number=1311),
        ),
        suppliers=(
            Supplier((GROCERIES,), _byn("3400.00"), ("бакалею", "консервы"), agreement_number=25, payments=6,
                     template=True),
            Supplier((BEVERAGES,), _byn("1700.00"), ("напитки", "минеральную воду"), agreement_number=54,
                     payments=5),
            Supplier((DAIRY,), _byn("1250.00"), ("молочную продукцию",), agreement_number=30, payments=5),
            Supplier((FOOD,), _byn("980.00"), ("хлебобулочные изделия", "кондитерские изделия"),
                     agreement_number=44, payments=4),
        ),
        special=(
            SpecialDocument(ACCEPTED, days_ago=0, recipient=GROCERIES, amount=_byn("2860.00"),
                            purpose="Оплата по договору № 25 за консервы"),
            SpecialDocument(REJECTED, days_ago=21, recipient=BEVERAGES, amount=_byn("1180.00"),
                            purpose="Оплата за напитки", rejection=VAGUE_PURPOSE),
        ),
    ),
}
