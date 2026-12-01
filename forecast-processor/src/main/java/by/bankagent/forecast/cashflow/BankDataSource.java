package by.bankagent.forecast.cashflow;

import java.time.LocalDate;
import java.util.List;

/** Bank data the forecast is computed from. A failed read raises {@code ApiException} with the bank's code. */
public interface BankDataSource {

    ClientFunds funds(long clientId);

    /** Executed and accepted documents of the client dated {@code from} or later. */
    List<BankDocument> documentsSince(long clientId, LocalDate from);
}
