"""Reproducible randomness: every series of the data set rolls its own dice."""
import random
from collections.abc import Sequence
from typing import TypeVar

SEED = 20261201

Option = TypeVar("Option")


class Dice:
    """Random numbers that depend only on the fixed seed and the key of the series.

    Built on Random.random() alone: its sequence for a string seed is the same in every Python 3 release.
    """

    def __init__(self, *key: object) -> None:
        self._random = random.Random(":".join(str(part) for part in (SEED, *key)))

    def between(self, low: int, high: int) -> int:
        """An integer from low to high, both included."""
        return low + int(self._random.random() * (high - low + 1))

    def pick(self, options: Sequence[Option]) -> Option:
        return options[self.between(0, len(options) - 1)]
