package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/** The single place that decides how amounts are rounded: to kopecks, half up. */
final class Kopecks {

    static final int SCALE = 2;
    static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    static final BigDecimal ZERO = round(BigDecimal.ZERO);

    private Kopecks() {
    }

    static BigDecimal round(BigDecimal amount) {
        return amount.setScale(SCALE, ROUNDING);
    }

    static BigDecimal sum(Collection<BigDecimal> amounts) {
        return round(amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
