"""Banks that serve the accounts of the data set."""
from dataclasses import dataclass

from seedgen import iban

# Balance account of current accounts of businesses in the Belarusian chart of accounts.
_CURRENT_ACCOUNT = "3012"


@dataclass(frozen=True)
class Bank:
    """The first four letters of the BIC are the bank code inside the account numbers of the bank."""

    name: str
    bic: str
    branch_id: int

    @property
    def code(self) -> str:
        return self.bic[:4]

    def account(self, tail: str) -> str:
        """Current account of the bank; tail is the 16 characters after the balance account."""
        return iban.with_check_digits(f"{self.code}{_CURRENT_ACCOUNT}{tail}")

    def branch(self) -> dict:
        """The branch of a client profile in the bank API shape."""
        return {"id": self.branch_id, "bic": self.bic, "nameBic": self.name}


SBER = Bank("ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X", 51)
ALPHA_AND_BETA = Bank("ЗАО 'БАНК АЛЬФА И БЕТА' Г.МИНСК", "ALBEBY2X", 112)
GAMMA_AND_OMEGA = Bank("ОАО 'БАНК ГАММА И ОМЕГА' Г.МИНСК", "GAOMBY2X", 128)
DVINA = Bank("ЗАО 'ДВИНА-БАНК' Г.ВИТЕБСК", "DVINBY2X", 304)

ALL = (SBER, ALPHA_AND_BETA, GAMMA_AND_OMEGA, DVINA)
