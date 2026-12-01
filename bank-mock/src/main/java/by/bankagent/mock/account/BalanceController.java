package by.bankagent.mock.account;

import java.util.List;

import by.bankagent.mock.common.AccessToken;
import by.bankagent.mock.common.ApiException;
import by.bankagent.mock.common.BankEndpoint;
import by.bankagent.mock.common.BankOperation;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BalanceController {

    private final AccountLedger ledger;
    private final IbanValidator ibanValidator;

    BalanceController(AccountLedger ledger, IbanValidator ibanValidator) {
        this.ledger = ledger;
        this.ibanValidator = ibanValidator;
    }

    @GetMapping("/api/v1/accounts/{accountNumber}/balance")
    @BankEndpoint(BankOperation.ACCOUNT_BALANCE)
    BalanceView balance(@PathVariable String accountNumber,
                        @RequestAttribute(AccessToken.REQUEST_ATTRIBUTE) AccessToken token) {
        if (!ibanValidator.isValid(accountNumber)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACCOUNT_NUMBER",
                    "Некорректный формат номера счета " + accountNumber);
        }
        List<AccountBalance> owners = ledger.findByNumber(accountNumber);
        if (owners.isEmpty()) {
            throw ApiException.notFound("ACCOUNT_NOT_FOUND", "Счет " + accountNumber + " не найден");
        }
        return owners.stream()
                .filter(owner -> token.allows(owner.clientId()))
                .findFirst()
                .map(BalanceView::of)
                .orElseThrow(() -> ApiException.forbidden("Счет " + accountNumber + " принадлежит другому клиенту"));
    }
}
