"""Clients and counterparties the organizers do not have: small businesses of different trades for a demo
where every participant works with a client of their own.

Counterparties are spread over several banks. ООО Триколор is both a client, with accounts in two banks,
and a fabric supplier in the directories of its customers, under the same accounts.
"""
from seedgen.banks import ALPHA_AND_BETA, DVINA, GAMMA_AND_OMEGA, SBER, Bank
from seedgen.catalog import Counterparty

_SOLE_PROPRIETOR = {"id": 2, "nameShort": "ИП", "description": "Индивидуальный предприниматель"}
_LEGAL_ENTITY = {"id": 1, "nameShort": "ЮЛ", "description": "Юридическое лицо"}
_COUNTRY = "БЕЛАРУСЬ"
_BYN = "933"


def _account(bank: Bank, unp: str, serial: int) -> str:
    """Account number made unique by the tax number of the owner and the serial of the account."""
    return bank.account(f"{unp}{serial:04d}{_BYN}")


def _counterparty(record_id: str, name: str, unp: str, bank: Bank) -> Counterparty:
    return Counterparty(record_id, name, unp, _account(bank, unp, 1), bank.name, bank.bic)


def _profile(client_id: int, name: str, unp: str, legal_form: dict, branch: Bank, banks: tuple[Bank, ...],
             address: tuple[str, str, str], chief: tuple[str, str]) -> dict:
    """address is the street with the house, the region and the postcode; chief is the name and the phone."""
    street, region, postcode = address
    chief_name, chief_phone = chief
    return {
        "id": client_id,
        "name": name,
        "branch": branch.branch(),
        "unp": unp,
        "type": legal_form,
        "lawAddress": {"address": street, "country": _COUNTRY, "region": region, "zip": postcode},
        "contacts": {"chiefName": chief_name, "chiefPhone": chief_phone},
        "accounts": [_account(bank, unp, serial) for serial, bank in enumerate(banks, start=10)],
    }


TRICOLOR = 2000000040
BAKERY = 2000000041
IT_COMPANY = 2000000042
LOGISTICS = 2000000043
FLORIST = 2000000044
CAR_SERVICE = 2000000045
PRINTING_HOUSE = 2000000046
DENTAL_CLINIC = 2000000047
CAFE = 2000000048
BUILDING_MATERIALS = 2000000049
SEWING_WORKSHOP = 2000000050
UPHOLSTERY = 2000000051
HOTEL = 2000000052
ATELIER = 2000000053
DAIRY_FARM = 2000000054
PLUMBER = 2000000055
CLEANING = 2000000056
FITNESS_CLUB = 2000000057
OPTICIAN = 2000000058
GROCERY = 2000000059

_TRICOLOR_NAME = "ООО Триколор"
_TRICOLOR_UNP = "193612748"
_TRICOLOR_BANKS = (ALPHA_AND_BETA, GAMMA_AND_OMEGA)

PROFILES: tuple[dict, ...] = (
    _profile(TRICOLOR, _TRICOLOR_NAME, _TRICOLOR_UNP, _LEGAL_ENTITY, ALPHA_AND_BETA, _TRICOLOR_BANKS,
             ("Тимирязева ул. 65", "Минская", "220035"), ("Лисовская Марина Олеговна", "375296104418")),
    _profile(BAKERY, "Индивидуальный предприниматель Ковальчук Ольга Николаевна", "192845317", _SOLE_PROPRIETOR,
             SBER, (SBER,), ("Кальварийская ул. 21", "Минская", "220073"),
             ("Ковальчук Ольга Николаевна", "375297352214")),
    _profile(IT_COMPANY, "ООО Кодлайн", "193518206", _LEGAL_ENTITY, SBER, (SBER, SBER),
             ("Притыцкого ул. 156", "Минская", "220017"), ("Яцкевич Артём Игоревич", "375445019327")),
    _profile(LOGISTICS, "ЧУП Дорожный экспресс", "691734025", _LEGAL_ENTITY, GAMMA_AND_OMEGA,
             (GAMMA_AND_OMEGA, SBER), ("Промышленная ул. 9", "Минская", "223050"),
             ("Шевчук Виталий Михайлович", "375293387105")),
    _profile(FLORIST, "Индивидуальный предприниматель Мельник Анна Викторовна", "193027461", _SOLE_PROPRIETOR,
             SBER, (SBER,), ("Сурганова ул. 43", "Минская", "220013"),
             ("Мельник Анна Викторовна", "375256120983")),
    _profile(CAR_SERVICE, "ООО Автосервис Колесо", "391256804", _LEGAL_ENTITY, DVINA, (DVINA,),
             ("Гагарина ул. 112", "Витебская", "210026"), ("Козлов Андрей Валерьевич", "375333614520")),
    _profile(PRINTING_HOUSE, "ЧУП Типография Литера", "192736059", _LEGAL_ENTITY, SBER, (SBER,),
             ("Октябрьская ул. 19", "Минская", "220030"), ("Бондаренко Ирина Сергеевна", "375297740312")),
    _profile(DENTAL_CLINIC, "ООО Стоматология Улыбка", "193284617", _LEGAL_ENTITY, ALPHA_AND_BETA,
             (ALPHA_AND_BETA,), ("Независимости пр. 117", "Минская", "220114"),
             ("Гончарова Татьяна Павловна", "375291926647")),
    _profile(CAFE, "Индивидуальный предприниматель Жук Дмитрий Павлович", "193465120", _SOLE_PROPRIETOR, SBER,
             (SBER, SBER), ("Зыбицкая ул. 6", "Минская", "220029"), ("Жук Дмитрий Павлович", "375445573018")),
    _profile(BUILDING_MATERIALS, "ОДО СтройДвор", "491638207", _LEGAL_ENTITY, GAMMA_AND_OMEGA,
             (GAMMA_AND_OMEGA, SBER), ("Речицкий пр. 34", "Гомельская", "246035"),
             ("Сидоренко Павел Николаевич", "375447016852")),
    _profile(SEWING_WORKSHOP, "ООО Швейная мастерская Нитка", "193741582", _LEGAL_ENTITY, SBER, (SBER,),
             ("Восточная ул. 41", "Минская", "220113"), ("Карпович Светлана Юрьевна", "375296640187")),
    _profile(UPHOLSTERY, "ЧУП Мебельный цех Уют", "591402736", _LEGAL_ENTITY, SBER, (SBER,),
             ("Горького ул. 88", "Гродненская", "230005"), ("Войтович Игорь Станиславович", "375336021945")),
    _profile(HOTEL, "ООО Гостиница Березина", "791285034", _LEGAL_ENTITY, GAMMA_AND_OMEGA, (GAMMA_AND_OMEGA,),
             ("Первомайская ул. 14", "Могилевская", "212030"), ("Новик Елена Александровна", "375295518306")),
    _profile(ATELIER, "Индивидуальный предприниматель Савицкая Елена Игоревна", "193859041", _SOLE_PROPRIETOR,
             SBER, (SBER,), ("Якуба Коласа ул. 28", "Минская", "220013"),
             ("Савицкая Елена Игоревна", "375298803562")),
    _profile(DAIRY_FARM, "ООО Молочная ферма Заречье", "691927350", _LEGAL_ENTITY, SBER, (SBER, DVINA),
             ("Центральная ул. 2, аг. Заречье", "Минская", "222840"),
             ("Ермаков Николай Иванович", "375297113486")),
    _profile(PLUMBER, "Индивидуальный предприниматель Лукашевич Сергей Андреевич", "193170594", _SOLE_PROPRIETOR,
             SBER, (SBER,), ("Есенина ул. 76", "Минская", "220025"),
             ("Лукашевич Сергей Андреевич", "375333290471")),
    _profile(CLEANING, "ООО ЭкоКлин", "193392816", _LEGAL_ENTITY, SBER, (SBER,),
             ("Платонова ул. 1Б", "Минская", "220005"), ("Мороз Ольга Владимировна", "375447725093")),
    _profile(FITNESS_CLUB, "ЧУП Фитнес-клуб Энергия", "291573648", _LEGAL_ENTITY, ALPHA_AND_BETA,
             (ALPHA_AND_BETA, SBER), ("Московская ул. 202", "Брестская", "224023"),
             ("Ткачук Роман Сергеевич", "375292461730")),
    _profile(OPTICIAN, "ООО Оптика Взгляд", "193604972", _LEGAL_ENTITY, SBER, (SBER,),
             ("Немига ул. 5", "Минская", "220030"), ("Левченко Наталья Викторовна", "375295047628")),
    _profile(GROCERY, "Индивидуальный предприниматель Гордеев Николай Петрович", "392048163", _SOLE_PROPRIETOR,
             DVINA, (DVINA,), ("Ленина ул. 47", "Витебская", "211440"),
             ("Гордеев Николай Петрович", "375295830149")),
)

# Monthly payees shared by the added clients.
MALL_LANDLORD = "CP-025"
SOZH_LANDLORD = "CP-026"
INDUSTRIAL_PARK = "CP-027"
CENTRAL_TAX_OFFICE = "CP-028"
LENINSKY_TAX_OFFICE = "CP-029"
CENTRAL_SOCIAL_FUND = "CP-030"
LENINSKY_SOCIAL_FUND = "CP-031"
ONLINE_TELECOM = "CP-032"
ALPHA_AND_BETA_PAYROLL = "CP-033"
GAMMA_AND_OMEGA_PAYROLL = "CP-034"
HOUSING_SERVICE = "CP-035"
POWER_SUPPLIER = "CP-036"
LEASING = "CP-037"
SECURITY = "CP-038"
ACCOUNTING_SOFTWARE = "CP-039"
# ООО Триколор as a supplier: its accounts in both banks.
TRICOLOR_IN_ALPHA_AND_BETA = "CP-040"
TRICOLOR_IN_GAMMA_AND_OMEGA = "CP-041"

DIRECTORY: tuple[Counterparty, ...] = (
    _counterparty(MALL_LANDLORD, "ООО Торговый центр Каштан", "191245870", GAMMA_AND_OMEGA),
    _counterparty(SOZH_LANDLORD, "ЧУП Арендная компания Сож", "491023567", ALPHA_AND_BETA),
    _counterparty(INDUSTRIAL_PARK, "ОАО Промпарк Восток", "192367451", DVINA),
    _counterparty(CENTRAL_TAX_OFFICE, "Налоговая инспекция Центрального района", "191000201", GAMMA_AND_OMEGA),
    _counterparty(LENINSKY_TAX_OFFICE, "Налоговая инспекция Ленинского района", "191000202", ALPHA_AND_BETA),
    _counterparty(CENTRAL_SOCIAL_FUND, "Управление ФСЗН Центрального района", "191000301", SBER),
    _counterparty(LENINSKY_SOCIAL_FUND, "Управление ФСЗН Ленинского района", "191000302", GAMMA_AND_OMEGA),
    _counterparty(ONLINE_TELECOM, "ООО Связь Онлайн", "192456781", ALPHA_AND_BETA),
    _counterparty(ALPHA_AND_BETA_PAYROLL, "ЗАО Банк Альфа и Бета, зарплатный проект", "807000112",
                  ALPHA_AND_BETA),
    _counterparty(GAMMA_AND_OMEGA_PAYROLL, "ОАО Банк Гамма и Омега, зарплатный проект", "807000128",
                  GAMMA_AND_OMEGA),
    _counterparty(HOUSING_SERVICE, "ЧУП ЖилКомСервис", "192567893", DVINA),
    _counterparty(POWER_SUPPLIER, "ООО Энергосбыт Центр", "192678904", SBER),
    _counterparty(LEASING, "ООО Лизинг Партнёр", "192789015", ALPHA_AND_BETA),
    _counterparty(SECURITY, "ООО Охранное агентство Щит", "192890126", GAMMA_AND_OMEGA),
    _counterparty(ACCOUNTING_SOFTWARE, "ООО Софт Сервис Бел", "192901237", SBER),
    *(Counterparty(record_id, _TRICOLOR_NAME, _TRICOLOR_UNP, _account(bank, _TRICOLOR_UNP, serial),
                   bank.name, bank.bic)
      for serial, (record_id, bank) in enumerate(
          ((TRICOLOR_IN_ALPHA_AND_BETA, ALPHA_AND_BETA), (TRICOLOR_IN_GAMMA_AND_OMEGA, GAMMA_AND_OMEGA)), start=10)),
    _counterparty("CP-042", "ООО Пряжа Полесья", "291334452", GAMMA_AND_OMEGA),
    _counterparty("CP-043", "ООО ХимКолор", "391445563", DVINA),
    _counterparty("CP-044", "ООО ШвейТехника", "192556674", SBER),
    _counterparty("CP-045", "ООО ТрансЛогистик Запад", "591667785", ALPHA_AND_BETA),
    _counterparty("CP-046", "ООО Мукомольный двор", "691778896", SBER),
    _counterparty("CP-047", "ОАО Молочный край", "791889907", GAMMA_AND_OMEGA),
    _counterparty("CP-048", "ООО Упаковка Профи", "192990018", DVINA),
    _counterparty("CP-049", "ООО Облачные решения", "193101129", ALPHA_AND_BETA),
    _counterparty("CP-050", "ООО Компьютерный мир", "193212230", SBER),
    _counterparty("CP-051", "ЧУП Кадровое агентство Профиль", "193323341", GAMMA_AND_OMEGA),
    _counterparty("CP-052", "ООО Топливная компания Магистраль", "193434452", SBER),
    _counterparty("CP-053", "ООО Шинный центр", "193545563", DVINA),
    _counterparty("CP-054", "ООО Автозапчасти Опт", "193656674", ALPHA_AND_BETA),
    _counterparty("CP-055", "ООО Цветочная база Флора", "193767785", GAMMA_AND_OMEGA),
    _counterparty("CP-056", "ООО Бумажная компания", "193878896", SBER),
    _counterparty("CP-057", "ООО Краски и полиграфия", "193989907", DVINA),
    _counterparty("CP-058", "ООО Дентал Снаб", "194090018", ALPHA_AND_BETA),
    _counterparty("CP-059", "ООО Медтехника Сервис", "194101129", GAMMA_AND_OMEGA),
    _counterparty("CP-060", "ООО Кофе Импорт", "194212230", SBER),
    _counterparty("CP-061", "ОАО Цементная компания Запад", "594323341", GAMMA_AND_OMEGA),
    _counterparty("CP-062", "ООО Лесопилка Бор", "694434452", ALPHA_AND_BETA),
    _counterparty("CP-063", "ООО Фурнитура и крепёж", "194545563", DVINA),
    _counterparty("CP-064", "ООО Мебельный поролон", "194656674", SBER),
    _counterparty("CP-065", "ООО Прачечная Белоснежка", "194767785", GAMMA_AND_OMEGA),
    _counterparty("CP-066", "ООО Продуктовая база Восток", "194878896", SBER),
    _counterparty("CP-067", "ООО Хозтовары Опт", "194989907", ALPHA_AND_BETA),
    _counterparty("CP-068", "ООО Корма и семена", "795090018", DVINA),
    _counterparty("CP-069", "ООО Агротехника", "795101129", GAMMA_AND_OMEGA),
    _counterparty("CP-070", "ООО Сантехника Опт", "195212230", SBER),
    _counterparty("CP-071", "ООО Клининг Химия", "195323341", ALPHA_AND_BETA),
    _counterparty("CP-072", "ООО Спорт Инвентарь", "195434452", GAMMA_AND_OMEGA),
    _counterparty("CP-073", "ООО Оптика Линз", "195545563", DVINA),
    _counterparty("CP-074", "ООО Рекламное агентство Форма", "195656674", SBER),
    _counterparty("CP-075", "ООО Бакалея Оптторг", "195767785", GAMMA_AND_OMEGA),
    _counterparty("CP-076", "ООО Напиток Опт", "195878896", ALPHA_AND_BETA),
)
