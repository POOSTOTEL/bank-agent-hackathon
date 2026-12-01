"""Belarusian IBAN: mask and ISO 13616 mod-97 check digits."""
import re

COUNTRY = "BY"
BBAN_LENGTH = 24

_MASK = re.compile(r"BY\d{2}[A-Z0-9]{4}\d{4}[A-Z0-9]{16}")
_MODULUS = 97


def with_check_digits(bban: str) -> str:
    """Builds the account number whose check digits match the given bank and account part."""
    if len(bban) != BBAN_LENGTH:
        raise ValueError(f"BBAN must have {BBAN_LENGTH} characters: {bban}")
    remainder = _as_number(bban + COUNTRY + "00") % _MODULUS
    return f"{COUNTRY}{_MODULUS + 1 - remainder:02d}{bban}"


def has_belarusian_format(account: str) -> bool:
    return _MASK.fullmatch(account) is not None


def has_valid_checksum(account: str) -> bool:
    """The account must already match the mask."""
    return _as_number(account[4:] + account[:4]) % _MODULUS == 1


def _as_number(text: str) -> int:
    return int("".join(str(int(symbol, 36)) for symbol in text))
