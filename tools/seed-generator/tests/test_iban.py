import unittest

from seedgen import banks, iban


class IbanTest(unittest.TestCase):

    def test_keeps_account_from_api_example_which_is_already_valid(self) -> None:
        self.assertEqual(iban.with_check_digits("BPSB30121962750139330000"), "BY02BPSB30121962750139330000")

    def test_replaces_wrong_check_digits_of_organizers_account(self) -> None:
        self.assertEqual(iban.with_check_digits("BPSB30121962750139330010"), "BY23BPSB30121962750139330010")

    def test_pads_single_digit_check_number_with_zero(self) -> None:
        account = iban.with_check_digits("BPSB30121962750139330000")

        self.assertEqual(account[2:4], "02")
        self.assertEqual(len(account), 28)

    def test_accepts_only_accounts_with_remainder_one(self) -> None:
        self.assertTrue(iban.has_valid_checksum("BY66BPSB30121962750139330012"))
        self.assertFalse(iban.has_valid_checksum("BY02BPSB30121962750139330010"))
        self.assertFalse(iban.has_valid_checksum("BY67BPSB30121962750139330012"))

    def test_recognises_belarusian_mask(self) -> None:
        self.assertTrue(iban.has_belarusian_format("BY66BPSB30121962750139330012"))
        self.assertFalse(iban.has_belarusian_format("BY66BPSB3012196275013933001"))
        self.assertFalse(iban.has_belarusian_format("RU66BPSB30121962750139330012"))
        self.assertFalse(iban.has_belarusian_format("BY66BPSB3O121962750139330012"))


class BankAccountTest(unittest.TestCase):

    def test_account_of_a_bank_carries_its_code_and_valid_check_digits(self) -> None:
        for bank in banks.ALL:
            with self.subTest(bank=bank.bic):
                account = bank.account("1936127480010933")

                self.assertEqual(account[4:12], bank.bic[:4] + "3012")
                self.assertTrue(iban.has_belarusian_format(account))
                self.assertTrue(iban.has_valid_checksum(account))

    def test_sber_accounts_are_built_as_the_organizers_ones(self) -> None:
        self.assertEqual(banks.SBER.account("1962750139330010"), "BY23BPSB30121962750139330010")

    def test_bic_codes_of_the_banks_differ(self) -> None:
        self.assertEqual(len({bank.code for bank in banks.ALL}), len(banks.ALL))


if __name__ == "__main__":
    unittest.main()
