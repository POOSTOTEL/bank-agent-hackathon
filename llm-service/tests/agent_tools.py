"""The agent's tool catalog for prompt checks on a real model.

Names and parameters repeat the records of `by.bankagent.contracts.agent.tool` (docs/architecture.md, section 5);
the descriptions the model sees in production belong to agent-processor, these are short stand-ins.
"""

from typing import Any

_DATE = {"type": "string", "format": "date"}
_MONEY = {"type": "string", "pattern": r"^-?\d+(\.\d+)?$"}


def _tool(name: str, description: str, properties: dict[str, Any], required: list[str] | None = None) -> dict[str, Any]:
    parameters: dict[str, Any] = {"type": "object", "properties": properties, "additionalProperties": False}
    if required:
        parameters["required"] = required
    return {"name": name, "description": description, "parameters": parameters}


AGENT_TOOLS: list[dict[str, Any]] = [
    _tool("get_client_profile", "Название клиента и список его счетов с реквизитами.", {}),
    _tool("get_balances", "Остатки по всем счетам клиента и итог по валютам.", {}),
    _tool(
        "find_counterparties",
        "Ищет получателей в справочнике контрагентов клиента по названию или УНП; возвращает кандидатов с оценкой.",
        {"query": {"type": "string", "minLength": 1}, "limit": {"type": "integer", "minimum": 1, "maximum": 20}},
        ["query"],
    ),
    _tool(
        "find_payments",
        "Ищет платёжные документы клиента по получателю, периоду, сумме, назначению и статусу.",
        {
            "counterparty": {"type": "string", "description": "Название получателя или УНП, как назвал пользователь"},
            "dateFrom": _DATE,
            "dateTo": _DATE,
            "amountFrom": _MONEY,
            "amountTo": _MONEY,
            "purposeContains": {"type": "string"},
            "statuses": {
                "type": "array",
                "items": {
                    "type": "string",
                    "enum": ["DRAFT", "READY_TO_SIGN", "AWAITING_SECOND_SIGNATURE", "ACCEPTED", "EXECUTED", "REJECTED"],
                },
            },
            "sort": {"type": "string", "enum": ["DATE_DESC", "DATE_ASC", "AMOUNT_DESC", "AMOUNT_ASC"]},
            "limit": {"type": "integer", "minimum": 1, "maximum": 100},
        },
    ),
    _tool(
        "summarize_payments",
        "Количество, сумма и средняя сумма платежей по всем документам, подходящим под фильтры, по каждой валюте.",
        {
            "counterparty": {"type": "string", "description": "Название получателя или УНП, как назвал пользователь"},
            "dateFrom": _DATE,
            "dateTo": _DATE,
            "amountFrom": _MONEY,
            "amountTo": _MONEY,
            "purposeContains": {"type": "string"},
            "statuses": {
                "type": "array",
                "items": {
                    "type": "string",
                    "enum": ["DRAFT", "READY_TO_SIGN", "AWAITING_SECOND_SIGNATURE", "ACCEPTED", "EXECUTED", "REJECTED"],
                },
            },
        },
    ),
    _tool(
        "prepare_payment",
        "Готовит черновик платежа по ссылке на прошлый документ или запись справочника; не отправляет его.",
        {
            "basedOnDocumentId": {"type": "integer"},
            "counterpartyId": {"type": "string"},
            "counterpartyAccountChoice": {"type": "string"},
            "amount": _MONEY,
            "purpose": {"type": "string"},
            "payerAccount": {"type": "string"},
            "currency": {"type": "string"},
        },
    ),
    _tool("get_pending_payment", "Платёж этого чата, ожидающий подтверждения, если он есть.", {}),
    _tool("cancel_payment", "Отменяет платёж этого чата, ожидающий подтверждения.", {}),
    _tool(
        "request_otp_dialog",
        "Просит интерфейс открыть окно ввода кода подтверждения для ожидающего платежа.",
        {},
    ),
    _tool(
        "forecast_cash_flow",
        "Прогноз остатка и достаточности средств на горизонте с учётом запланированных платежей.",
        {
            "horizonDays": {"type": "integer", "minimum": 1},
            "horizonDate": _DATE,
            "account": {"type": "string"},
            "plannedPayments": {
                "type": "array",
                "items": {
                    "type": "object",
                    "properties": {"amount": _MONEY, "date": _DATE, "description": {"type": "string"}},
                    "required": ["amount"],
                },
            },
        },
    ),
    _tool("get_reasoning_trace", "Трасса прошлого хода: шаги, их результаты, факты и допущения.", {}),
]
