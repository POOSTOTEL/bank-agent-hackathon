package by.bankagent.bankadapter.support;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.contracts.bankadapter.PaymentStatus;

/** Settings of the adapter for tests that build its classes without Spring; the values repeat application.yml. */
public final class TestSettings {

    public static final String SIGNING_SECRET = "test-signing-secret";
    public static final Duration TOKEN_TTL = Duration.ofMinutes(5);

    public static final BankAdapterProperties PROPERTIES = new BankAdapterProperties(
            ZoneId.of("Europe/Minsk"),
            new BankAdapterProperties.Token(SIGNING_SECRET, TOKEN_TTL),
            new BankAdapterProperties.Retry(3, Duration.ofMillis(10), 2.0, Duration.ofMillis(40)),
            100,
            Map.of(
                    PaymentStatus.DRAFT, 17001,
                    PaymentStatus.READY_TO_SIGN, 17010,
                    PaymentStatus.AWAITING_SECOND_SIGNATURE, 17015,
                    PaymentStatus.ACCEPTED, 17020,
                    PaymentStatus.EXECUTED, 17041,
                    PaymentStatus.REJECTED, 17050),
            new BankAdapterProperties.DraftDefaults("INTERNET_CLIENT", "1", "21", "1", "112", "933"));

    private TestSettings() {
    }
}
