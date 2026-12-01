import unittest

from seedgen.dice import Dice


class DiceTest(unittest.TestCase):

    def test_repeats_sequence_for_the_same_key(self) -> None:
        first = [Dice("rent", 2000000020).between(1, 1000) for _ in range(3)]
        second = [Dice("rent", 2000000020).between(1, 1000) for _ in range(3)]

        self.assertEqual(first, second)

    def test_gives_different_sequences_for_different_keys(self) -> None:
        rent = Dice("rent", 2000000020)
        tax = Dice("tax", 2000000020)

        self.assertNotEqual([rent.between(1, 10**6) for _ in range(5)], [tax.between(1, 10**6) for _ in range(5)])

    def test_between_covers_both_bounds_and_nothing_else(self) -> None:
        dice = Dice("bounds")

        rolled = {dice.between(-1, 1) for _ in range(200)}

        self.assertEqual(rolled, {-1, 0, 1})

    def test_picks_every_option(self) -> None:
        dice = Dice("options")

        picked = {dice.pick(("a", "b", "c")) for _ in range(200)}

        self.assertEqual(picked, {"a", "b", "c"})


if __name__ == "__main__":
    unittest.main()
