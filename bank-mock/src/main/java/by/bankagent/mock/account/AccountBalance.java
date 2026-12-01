package by.bankagent.mock.account;

import java.math.BigDecimal;

public record AccountBalance(long clientId, String accountNumber, BigDecimal amount) {
}
